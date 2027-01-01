use super::*;
use chacha20poly1305::{
    aead::{Aead, KeyInit},
    ChaCha20Poly1305,
};
use flate2::{read::DeflateDecoder, write::DeflateEncoder, Compression};
use futures_util::{SinkExt, StreamExt};
use std::io::Read;
use tokio_tungstenite::{
    connect_async_with_config,
    tungstenite::{client::IntoClientRequest, protocol::WebSocketConfig, Message},
};

pub(super) struct Signaling<'a> {
    config: &'a Config,
    key: &'a [u8; 32],
    job: &'a Job,
    trusted: bool,
    invitation: String,
    http: reqwest::Client,
    written: Option<(String, String)>,
}

impl<'a> Signaling<'a> {
    pub(super) fn new(
        config: &'a Config,
        key: &'a [u8; 32],
        job: &'a Job,
        trusted: bool,
        invitation: String,
    ) -> Result<Self> {
        let http = reqwest::Client::builder()
            .redirect(reqwest::redirect::Policy::none())
            .timeout(Duration::from_secs(10))
            .build()
            .map_err(|_| CONFIG)?;
        Ok(Self {
            config,
            key,
            job,
            trusted,
            invitation,
            http,
            written: None,
        })
    }

    fn derive(&self, label: &str) -> [u8; 32] {
        let mut output = [0; 32];
        hkdf::Hkdf::<sha2::Sha256>::new(Some(b"monica-rtc/1"), self.key)
            .expand(label.as_bytes(), &mut output)
            .expect("32-byte HKDF output");
        output
    }

    fn slot(&self, offer: bool, id: &str) -> String {
        let key = if offer {
            self.derive("offer")
        } else {
            self.derive(&format!("answer/{id}"))
        };
        URL_SAFE_NO_PAD.encode(key)
    }

    fn seal(&self, offer: bool, id: &str, sdp: &str) -> Result<String> {
        let mut encoder = DeflateEncoder::new(Vec::new(), Compression::fast());
        let message = (now()? + TTL, offer, id, sdp);
        serde_json::to_writer(&mut encoder, &message).map_err(|_| FAILED)?;
        let bytes = encoder.finish().map_err(|_| FAILED)?;
        let mut nonce = [0; 12];
        rand::rngs::OsRng.fill_bytes(&mut nonce);
        let encrypted = ChaCha20Poly1305::new(&self.derive("signal").into())
            .encrypt(&nonce.into(), bytes.as_slice())
            .map_err(|_| FAILED)?;
        let encoded = URL_SAFE_NO_PAD.encode([nonce.as_slice(), encrypted.as_slice()].concat());
        if encoded.len() > MAX_CODE - 128 {
            return Err(INVALID);
        }
        Ok(encoded)
    }

    fn open(&self, encoded: &str, expected: Option<&str>) -> Result<(String, String)> {
        if !(38..=MAX_CODE).contains(&encoded.len()) {
            return Err(INVALID);
        }
        let bytes = URL_SAFE_NO_PAD.decode(encoded).map_err(|_| INVALID)?;
        let (nonce, encrypted) = bytes.split_at(12);
        let packed = ChaCha20Poly1305::new(&self.derive("signal").into())
            .decrypt(nonce.into(), encrypted)
            .map_err(|_| INVALID)?;
        let reader = DeflateDecoder::new(packed.as_slice()).take(65537);
        let (expires, offer, id, sdp): (u64, bool, String, String) =
            serde_json::from_reader(reader).map_err(|_| INVALID)?;
        if expires < now()? || expires > now()? + TTL + 30 {
            return Err("pairing_expired");
        }
        if offer != expected.is_none()
            || expected.is_some_and(|e| id != e)
            || !peering::identifier(&id)
            || sdp.len() > 65536
            || sdp.lines().filter(|l| l.starts_with("m=")).count() != 1
            || !sdp.contains("m=application ")
            || sdp
                .lines()
                .filter(|l| l.starts_with("a=candidate:"))
                .count()
                > 64
        {
            return Err(INVALID);
        }
        Ok((id, sdp))
    }

    fn dav(&self, method: reqwest::Method, slot: &str) -> reqwest::RequestBuilder {
        let url = format!(
            "{}/monica-rtc-{slot}.bin",
            self.config.endpoint.trim_end_matches('/')
        );
        let request = self
            .http
            .request(method, url)
            .header("Cache-Control", "no-store");
        if self.config.username.is_empty() {
            request
        } else {
            request.basic_auth(&self.config.username, Some(&self.config.password))
        }
    }

    async fn websocket(&self, slot: &str, body: Option<&str>) -> Result<String> {
        let mut request = self
            .config
            .endpoint
            .as_str()
            .into_client_request()
            .map_err(|_| CONFIG)?;
        if !self.config.password.is_empty() {
            request.headers_mut().insert(
                "Authorization",
                format!("Bearer {}", self.config.password)
                    .parse()
                    .map_err(|_| CONFIG)?,
            );
        }
        let limits = WebSocketConfig::default()
            .max_frame_size(Some(MAX_CODE + 256))
            .max_message_size(Some(MAX_CODE + 256));
        let (mut socket, _) = connect_async_with_config(request, Some(limits), true)
            .await
            .map_err(|_| FAILED)?;
        let payload = json!({"slot":slot,"data":body}).to_string();
        socket
            .send(Message::Text(payload.into()))
            .await
            .map_err(|_| FAILED)?;
        while let Some(Ok(message)) = socket.next().await {
            match message {
                Message::Text(text) => return Ok(text.to_string()),
                Message::Ping(_) | Message::Pong(_) => continue,
                _ => break,
            }
        }
        Err(FAILED)
    }

    pub(super) async fn send(&mut self, offer: bool, id: &str, sdp: &str) -> Result<()> {
        let encoded = self.seal(offer, id, sdp)?;
        let slot = self.slot(offer, id);
        let code = match self.config.mode.as_str() {
            "manual" => Some(if !offer {
                format!("MRTC1:A:{encoded}")
            } else if self.trusted {
                format!("MRTC1:T:{encoded}")
            } else {
                format!(
                    "MRTC1:P:{}:{}:{encoded}",
                    now()? + TTL,
                    URL_SAFE_NO_PAD.encode(self.key)
                )
            }),
            mode => {
                if mode == "dav" {
                    let response = self
                        .dav(reqwest::Method::PUT, &slot)
                        .body(encoded)
                        .send()
                        .await
                        .map_err(|_| FAILED)?;
                    if !response.status().is_success() {
                        return Err(FAILED);
                    }
                    if let Some(tag) = response
                        .headers()
                        .get("etag")
                        .and_then(|t| t.to_str().ok())
                        .filter(|t| t.starts_with('"'))
                    {
                        self.written = Some((slot, tag.to_owned()));
                    }
                } else if timeout(
                    Duration::from_secs(12),
                    self.websocket(&slot, Some(&encoded)),
                )
                .await
                .map_err(|_| FAILED)??
                    != "ok"
                {
                    return Err(FAILED);
                }
                if offer && !self.trusted {
                    Some(format!(
                        "MRTC1:P:{}:{}",
                        now()? + TTL,
                        URL_SAFE_NO_PAD.encode(self.key)
                    ))
                } else {
                    None
                }
            }
        };
        self.job.update(|p| {
            p.rtc_code = code;
            p.phase = if offer && self.config.mode == "manual" {
                "rtc_answer"
            } else {
                "rtc_connecting"
            };
        });
        Ok(())
    }

    pub(super) async fn receive(&self, id: Option<&str>) -> Result<(String, String)> {
        if self.config.mode == "manual" {
            if id.is_none() {
                let payload = if self.trusted {
                    self.invitation.strip_prefix("MRTC1:T:")
                } else {
                    self.invitation.split(':').nth(4)
                };
                return self.open(payload.ok_or(INVALID)?, None);
            }
            loop {
                if let Some(answer) = self.job.rtc.answer.lock().map_err(|_| FAILED)?.take() {
                    return self.open(answer.strip_prefix("MRTC1:A:").ok_or(INVALID)?, id);
                }
                sleep(Duration::from_millis(100)).await;
            }
        }
        let slot = self.slot(id.is_none(), id.unwrap_or_default());
        loop {
            let text = if self.config.mode == "dav" {
                let mut response = self
                    .dav(reqwest::Method::GET, &slot)
                    .send()
                    .await
                    .map_err(|_| FAILED)?;
                if response.status() == reqwest::StatusCode::NOT_FOUND {
                    String::new()
                } else {
                    if !response.status().is_success() {
                        return Err(FAILED);
                    }
                    let mut bytes = Vec::new();
                    while let Some(chunk) = response.chunk().await.map_err(|_| FAILED)? {
                        if bytes.len() + chunk.len() > MAX_CODE {
                            return Err(INVALID);
                        }
                        bytes.extend_from_slice(&chunk);
                    }
                    String::from_utf8(bytes).map_err(|_| INVALID)?
                }
            } else {
                timeout(Duration::from_secs(35), self.websocket(&slot, None))
                    .await
                    .map_err(|_| FAILED)??
            };
            if !text.is_empty() {
                match self.open(&text, id) {
                    Err("pairing_expired") => (),
                    result => return result,
                }
            }
            sleep(Duration::from_secs(if self.config.poll == 0 {
                5
            } else {
                self.config.poll
            }))
            .await;
        }
    }

    // Removal of our own envelope must not delay the user's six-digit check.
    pub(super) fn cleanup(&self) -> Option<tokio::task::JoinHandle<()>> {
        let (slot, etag) = self.written.as_ref()?;
        let request = self
            .dav(reqwest::Method::DELETE, slot)
            .header("If-Match", etag);
        Some(tokio::spawn(async move {
            let _ = timeout(Duration::from_secs(2), request.send()).await;
        }))
    }
}
