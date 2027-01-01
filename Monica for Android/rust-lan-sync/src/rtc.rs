//! Explicit, user-configured signaling only. No endpoint is built into the transport.
use super::*;
use std::time::{SystemTime, UNIX_EPOCH};
use tokio::time::{sleep, timeout};
use webrtc::{
    api::{setting_engine::SettingEngine, APIBuilder},
    data_channel::{
        data_channel_init::RTCDataChannelInit, data_channel_state::RTCDataChannelState,
    },
    ice::network_type::NetworkType,
    ice_transport::ice_server::RTCIceServer,
    peer_connection::policy::ice_transport_policy::RTCIceTransportPolicy,
    peer_connection::{
        configuration::RTCConfiguration, sdp::session_description::RTCSessionDescription,
    },
};
mod signal;
mod stream;
#[cfg(test)]
mod tests;

const INVALID: &str = "invalid_invitation";
const CONFIG: &str = "rtc_config";
const FAILED: &str = "rtc_signaling";
const TTL: u64 = 180;
const MAX_CODE: usize = 32_768;

#[derive(Default)]
pub(super) struct Control {
    pub(super) active: AtomicBool,
    answer: Mutex<Option<String>>,
    pub(super) continuous: AtomicBool,
    pub(super) next: Mutex<Option<Prepared>>,
    pub(super) confirmed: AtomicBool,
}

#[derive(Deserialize, Default)]
#[serde(default, deny_unknown_fields)]
struct Config {
    mode: String,
    endpoint: String,
    username: String,
    password: String,
    stun: String,
    turn: String,
    turn_user: String,
    turn_password: String,
    relay_only: bool,
    poll: u64,
}

impl Config {
    fn validate(&self) -> Result<()> {
        if self.mode != "manual" {
            let url = reqwest::Url::parse(&self.endpoint).map_err(|_| CONFIG)?;
            if !matches!(
                (self.mode.as_str(), url.scheme()),
                ("dav", "https") | ("ws", "wss")
            ) || !url.username().is_empty()
                || url.password().is_some()
                || url.host().is_none()
                || url.query().is_some()
                || url.fragment().is_some()
                || self.endpoint.len() > 2048
                || self.password.len() > 2048
                || self.username.len() > 512
                || self.username.contains(':')
                || (self.poll != 0 && !(3..=60).contains(&self.poll))
            {
                return Err(CONFIG);
            }
        }
        if self.relay_only && self.turn.is_empty() {
            return Err(CONFIG);
        }
        self.ice()?;
        Ok(())
    }

    fn ice(&self) -> Result<Vec<RTCIceServer>> {
        let mut servers = Vec::new();
        for (value, relay) in [(&self.stun, false), (&self.turn, true)] {
            if value.is_empty() || (!relay && self.relay_only) {
                continue;
            }
            let urls: Vec<_> = value.split_whitespace().map(str::to_owned).collect();
            if urls.is_empty() || urls.len() > 4 {
                return Err(CONFIG);
            }
            for url in &urls {
                if url.len() > 512
                    || url.contains('@')
                    || !url.starts_with(if relay { "turn:" } else { "stun:" })
                    || webrtc::ice::url::Url::parse_url(url)
                        .map_err(|_| CONFIG)?
                        .proto
                        != webrtc::ice::url::ProtoType::Udp
                {
                    return Err(CONFIG);
                }
            }
            let mut server = RTCIceServer {
                urls,
                ..Default::default()
            };
            if relay {
                if self.turn_user.is_empty() || self.turn_password.is_empty() {
                    return Err(CONFIG);
                }
                server.username = self.turn_user.clone();
                server.credential = self.turn_password.clone();
            }
            servers.push(server);
        }
        Ok(servers)
    }
}

fn now() -> Result<u64> {
    Ok(SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(|_| INVALID)?
        .as_secs())
}

pub(super) fn request(value: &Value) -> Result<Value> {
    let op = string(value, "operation")?;
    if matches!(op, "rtc_answer" | "rtc_confirm") {
        let job = job(value["handle"].as_u64().ok_or(INVALID)?)?;
        job.check()?;
        let p = job.progress.lock().map_err(|_| FAILED)?;
        if op == "rtc_confirm"
            && p.phase == "rtc_verify"
            && p.rtc_check.as_deref() == Some(string(value, "digits")?)
        {
            job.rtc.confirmed.store(true, Ordering::Release);
        } else if op == "rtc_answer" && p.phase == "rtc_answer" {
            let response = string(value, "code")?;
            if !response.starts_with("MRTC1:A:") || response.len() > MAX_CODE {
                return Err(INVALID);
            }
            *job.rtc.answer.lock().map_err(|_| FAILED)? = Some(response.to_owned());
        } else {
            return Err("not_ready");
        }
        return Ok(json!({}));
    }
    if op == "rtc_next" {
        let job = job(value["handle"].as_u64().ok_or(INVALID)?)?;
        job.check()?;
        let next = prepare(value)?;
        let mut progress = job.progress.lock().map_err(|_| FAILED)?;
        let prior = progress.peer.as_ref().ok_or(INVALID)?;
        let device = next.device.as_ref().ok_or(INVALID)?;
        let pair_id = match progress.phase {
            "rtc_ready" => &prior.pairing.pair_id,
            "rtc_idle" => &prior.device.pair_id,
            _ => return Err("not_ready"),
        };
        if next.expected_device.as_ref() != Some(&prior.device.device_id)
            || device.pair_id.is_empty()
            || &device.pair_id != pair_id
        {
            return Err("not_ready");
        }
        *job.rtc.next.lock().map_err(|_| FAILED)? = Some(next);
        progress.phase = "checking";
        return Ok(json!({"handle":value["handle"]}));
    }
    let config: Config = serde_json::from_value(value["rtc"].clone()).map_err(|_| CONFIG)?;
    config.validate()?;
    if op == "rtc_test_ice" {
        return test_ice(config);
    }
    if op == "rtc_validate" {
        return Ok(json!({}));
    }
    if op != "rtc_start" {
        return Err("invalid_request");
    }
    start_rtc(value, config)
}

fn start_rtc(value: &Value, config: Config) -> Result<Value> {
    let mut prepared = prepare(value)?;
    let device = prepared.device.as_mut().ok_or("invalid_device")?;
    let trusted = prepared.expected_device.is_some();
    if trusted == (device.revision == "pairing-only-v1") {
        return Err(INVALID);
    }
    let invitation = value["invitation"].as_str().unwrap_or("");
    if invitation.len() > MAX_CODE {
        return Err(INVALID);
    }
    if !trusted && !invitation.is_empty() {
        let fields = if config.mode == "manual" { 5 } else { 4 };
        if invitation.split(':').count() != fields {
            return Err(INVALID);
        }
    }
    let host = if trusted && config.mode != "manual" {
        device.device_id.as_str() < prepared.expected_device.as_deref().unwrap()
    } else {
        invitation.is_empty()
    };
    let key = if trusted {
        if device.pair_id.is_empty() {
            return Err(INVALID);
        }
        peering::secret_key(string(value, "trusted_key")?)?
    } else if host {
        prepared.secrets.pair_id = peering::random_id();
        prepared.secrets.trusted_key = peering::random_key();
        device.pair_id = prepared.secrets.pair_id.clone();
        peering::secret_key(&peering::random_key())?
    } else {
        let mut parts = invitation.split(':');
        if parts.next() != Some("MRTC1") || parts.next() != Some("P") {
            return Err(INVALID);
        }
        let expires = parts
            .next()
            .and_then(|s| s.parse::<u64>().ok())
            .ok_or(INVALID)?;
        if expires < now()? || expires > now()? + TTL + 30 {
            return Err("pairing_expired");
        }
        peering::secret_key(parts.next().ok_or(INVALID)?)?
    };
    let previous = if trusted && value["rtc_sent"].as_str() == Some(&device.revision) {
        value["rtc_previous"]
            .as_str()
            .filter(|s| !s.is_empty() && s.len() <= 128)
            .map(str::to_owned)
    } else {
        None
    };
    let job = Job::new("rtc_connecting");
    job.rtc.active.store(true, Ordering::Release);
    job.rtc.continuous.store(
        config.mode == "manual" && value["rtc_continuous"].as_bool() == Some(true),
        Ordering::Release,
    );
    let handle = register(job.clone())?;
    let invitation = invitation.to_owned();
    std::thread::spawn(move || {
        let mut incoming = prepared.incoming.clone();
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let runtime = tokio::runtime::Builder::new_multi_thread().worker_threads(2)
                .enable_all().build().map_err(|_| "unavailable")?;
            let connected = runtime.block_on(async {
                tokio::select! {
                    result = timeout(Duration::from_secs(TTL), connect(config, &key, &job, host, trusted, invitation)) =>
                        result.map_err(|_| "pairing_expired")?,
                    _ = async { while job.check().is_ok() { sleep(Duration::from_millis(100)).await; } } => Err("cancelled"),
                }
            })?;
            let (wire, pc, cleanup) = connected;
            let result = transport::run_session(wire, prepared, &job, host, &key, &mut incoming, previous);
            runtime.block_on(async {
                let close = timeout(Duration::from_secs(2), pc.close());
                let _ = tokio::join!(close, async {
                    if let Some(task) = cleanup {
                        if job.check().is_err() {
                            task.abort();
                        }
                        let _ = task.await;
                    }
                });
            });
            result
        })).unwrap_or(Err("connection_failed"));
        job.update(|p| {
            p.rtc_code = None;
            p.rtc_check = None;
        });
        complete(&job, result, &incoming);
    });
    Ok(json!({"handle":handle}))
}

async fn create_transport(
    config: &Config,
) -> Result<(
    webrtc::peer_connection::RTCPeerConnection,
    Arc<webrtc::data_channel::RTCDataChannel>,
)> {
    let mut settings = SettingEngine::default();
    settings.set_ice_timeouts(
        Some(Duration::from_secs(15)),
        Some(Duration::from_secs(150)),
        Some(Duration::from_secs(3)),
    );
    settings.set_network_types(vec![NetworkType::Udp4, NetworkType::Udp6]);
    settings.set_ice_multicast_dns_mode(webrtc::ice::mdns::MulticastDnsMode::Disabled);
    settings.set_include_loopback_candidate(cfg!(test));
    let api = APIBuilder::new().with_setting_engine(settings).build();
    let pc = api
        .new_peer_connection(RTCConfiguration {
            ice_servers: config.ice()?,
            ice_transport_policy: if config.relay_only {
                RTCIceTransportPolicy::Relay
            } else {
                RTCIceTransportPolicy::All
            },
            ..Default::default()
        })
        .await
        .map_err(|_| CONFIG)?;
    let channel = pc
        .create_data_channel(
            "monica-v1",
            Some(RTCDataChannelInit {
                negotiated: Some(0),
                ordered: Some(true),
                ..Default::default()
            }),
        )
        .await
        .map_err(|_| FAILED)?;
    Ok((pc, channel))
}

async fn gather(pc: &webrtc::peer_connection::RTCPeerConnection, host: bool) -> Result<String> {
    let local = if host {
        pc.create_offer(None).await
    } else {
        pc.create_answer(None).await
    }
    .map_err(|_| FAILED)?;
    let mut gathering = pc.gathering_complete_promise().await;
    pc.set_local_description(local).await.map_err(|_| FAILED)?;
    timeout(Duration::from_secs(25), gathering.recv())
        .await
        .map_err(|_| "connection_failed")?;
    let sdp = pc.local_description().await.ok_or(FAILED)?.sdp;
    if !sdp.contains("a=candidate:") {
        return Err("connection_failed");
    }
    Ok(sdp)
}

// Test the configured ICE services without opening a vault or advertising a peer.
fn test_ice(config: Config) -> Result<Value> {
    let job = Job::new("rtc_connecting");
    let handle = register(job.clone())?;
    std::thread::spawn(move || {
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let runtime = tokio::runtime::Builder::new_current_thread()
                .enable_all().build().map_err(|_| "unavailable")?;
            runtime.block_on(async {
                let (pc, _channel) = create_transport(&config).await?;
                let result = tokio::select! {
                    result = gather(&pc, true) => result,
                    _ = async { while job.check().is_ok() { sleep(Duration::from_millis(100)).await; } } => Err("cancelled"),
                };
                let _ = timeout(Duration::from_secs(2), pc.close()).await;
                let sdp = result?;
                if !config.turn.is_empty() && !sdp.contains(" typ relay ") {
                    return Err("turn_unavailable");
                }
                if !config.relay_only && !config.stun.is_empty() && !sdp.contains(" typ srflx ") {
                    return Err("stun_unavailable");
                }
                job.check()
            })
        })).unwrap_or(Err("connection_failed"));
        job.update(|p| {
            p.phase = match result {
                Ok(()) => "completed",
                Err("cancelled") => "cancelled",
                Err(_) => "failed",
            };
            p.error = result.err();
        });
    });
    Ok(json!({"handle":handle}))
}

async fn connect(
    config: Config,
    key: &[u8; 32],
    job: &Job,
    host: bool,
    trusted: bool,
    invitation: String,
) -> Result<(
    stream::Wire,
    webrtc::peer_connection::RTCPeerConnection,
    Option<tokio::task::JoinHandle<()>>,
)> {
    let (pc, channel) = create_transport(&config).await?;
    let wire = stream::Wire::new(channel.clone());
    let mut signaling = signal::Signaling::new(&config, key, job, trusted, invitation)?;
    let offer_id = if host {
        peering::random_id()
    } else {
        let (id, sdp) = signaling.receive(None).await?;
        pc.set_remote_description(RTCSessionDescription::offer(sdp).map_err(|_| INVALID)?)
            .await
            .map_err(|_| INVALID)?;
        id
    };
    let sdp = gather(&pc, host).await?;
    signaling.send(host, &offer_id, &sdp).await?;
    if host {
        let (_, response) = signaling.receive(Some(&offer_id)).await?;
        pc.set_remote_description(RTCSessionDescription::answer(response).map_err(|_| INVALID)?)
            .await
            .map_err(|_| INVALID)?;
    }
    while channel.ready_state() != RTCDataChannelState::Open {
        if channel.ready_state() == RTCDataChannelState::Closed {
            return Err("connection_closed");
        }
        sleep(Duration::from_millis(70)).await;
    }
    job.update(|p| {
        p.phase = "authenticating";
        p.rtc_code = None;
    });
    Ok((wire, pc, signaling.cleanup()))
}
