use super::*;
use crate::tests::{serial_sessions, TestDirectory};
use std::time::Instant;

fn wait_for(handle: u64, phase: &str) -> Progress {
    let until = Instant::now() + Duration::from_secs(35);
    loop {
        let p = job(handle).unwrap().progress.lock().unwrap().clone();
        if p.phase == phase {
            return p;
        }
        assert!(
            p.phase != "failed" && Instant::now() < until,
            "{} {:?} wanted {phase}",
            p.phase,
            p.error
        );
        std::thread::sleep(Duration::from_millis(20));
    }
}

#[test]
fn manual_pair_then_transfer_over_real_sctp() {
    exercise_pair(json!({"mode":"manual"}));
}

#[test]
#[ignore = "requires the loopback fixtures in tools/rtc-signaling/test_peers.py"]
fn assisted_pair_and_reconnect() {
    for (mode, endpoint) in [
        ("dav", "http://127.0.0.1:18764/dav"),
        ("ws", "ws://127.0.0.1:18765/rtc"),
    ] {
        exercise_pair(json!({"mode":mode,"endpoint":endpoint,"username":"fixture",
            "password":std::env::var("RTC_FIXTURE_TOKEN").unwrap(),"poll":1}));
    }
}

fn start_fixture(input: &Value) -> u64 {
    // The integration fixture runs on loopback. The public entry point always
    // enforces TLS and is exercised separately by unsafe_endpoints_fail_before_connecting.
    let result = if input["rtc"]["mode"] == "manual" {
        crate::request(input.clone())
    } else {
        start_rtc(input, serde_json::from_value(input["rtc"].clone()).unwrap())
    };
    result.unwrap()["handle"].as_u64().unwrap()
}

fn wait_code(handle: u64) -> String {
    let deadline = Instant::now() + Duration::from_secs(20);
    loop {
        let p = job(handle).unwrap().progress.lock().unwrap().clone();
        if let Some(code) = p.rtc_code {
            return code;
        }
        assert!(
            p.error.is_none() && Instant::now() < deadline,
            "{:?}",
            p.error
        );
        std::thread::sleep(Duration::from_millis(30));
    }
}

fn negotiate(inputs: &mut [Value]) -> [u64; 2] {
    let left = start_fixture(&inputs[0]);
    if inputs[0]["rtc"]["mode"] == "manual" || inputs[0]["expected_device_id"].is_null() {
        inputs[1]["invitation"] = json!(wait_code(left));
    }
    let right = start_fixture(&inputs[1]);
    if inputs[0]["rtc"]["mode"] == "manual" {
        let answer = wait_code(right);
        crate::request(json!({"operation":"rtc_answer","handle":left,"code":answer})).unwrap();
    }
    [left, right]
}

fn exercise_pair(config: Value) {
    exercise_pair_with_reconnect(config.clone(), config);
}

fn exercise_pair_with_reconnect(config: Value, reconnect: Value) {
    let _guard = serial_sessions();
    let temp = TestDirectory::new();
    let mut inputs = Vec::new();
    for id in ["left", "right"] {
        let outgoing = temp.directory(&format!("{id}-out"));
        std::fs::write(outgoing.join("changes.mdbxsync"), b"pair").unwrap();
        inputs.push(json!({"operation":"rtc_start","protocol":2,"rtc":config,
            "vault_id":"fixture","device":{"device_id":id,"name":id,"content_type":"vault",
            "revision":"pairing-only-v1","vault_content_version":2,"sync_mode":"bidirectional"},
            "incoming_directory":temp.directory(id),"outgoing_directory":outgoing,"content_key":peering::random_key()}));
    }
    let continuous = config["mode"] == "manual";
    for input in &mut inputs {
        input["rtc_continuous"] = json!(continuous);
    }
    let [left, right] = negotiate(&mut inputs);
    let check = wait_for(left, "rtc_verify").rtc_check.unwrap();
    assert_eq!(check, wait_for(right, "rtc_verify").rtc_check.unwrap());
    for handle in [left, right] {
        assert!(crate::request(
            json!({"operation":"rtc_confirm","handle":handle,"digits":"wrong"})
        )
        .is_err());
        crate::request(json!({"operation":"rtc_confirm","handle":handle,"digits":check})).unwrap();
    }
    for handle in [left, right] {
        wait_for(handle, "received");
        crate::request(json!({"operation":"acknowledge","handle":handle,"success":true})).unwrap();
    }
    for (i, handle) in [left, right].into_iter().enumerate() {
        let peer = wait_for(handle, "rtc_ready").peer.unwrap();
        let input = &mut inputs[i];
        input["operation"] = json!("rtc_next");
        input["handle"] = json!(handle);
        input["device"]["revision"] = json!("content");
        input["device"]["pair_id"] = json!(peer.pairing.pair_id);
        input["expected_device_id"] = json!(peer.device.device_id);
        input["trusted_key"] = json!(peer.pairing.trusted_key);
        let out = temp.directory(&format!("out{i}"));
        std::fs::write(out.join("changes.mdbxsync"), vec![i as u8; 195000]).unwrap();
        input["outgoing_directory"] = json!(out);
        input["incoming_directory"] = json!(temp.directory(&format!("in{i}")));
        crate::request(input.clone()).unwrap();
    }
    for (i, handle) in [left, right].into_iter().enumerate() {
        let dir = wait_for(handle, "received").received_directory.unwrap();
        assert_eq!(
            std::fs::read(dir.join("changes.mdbxsync")).unwrap(),
            vec![1 - i as u8; 195000]
        );
        crate::request(json!({"operation":"acknowledge","handle":handle,"success":true})).unwrap();
    }
    if continuous {
        // A full round, an idle round, and a change over the same manual connection.
        for round in 0..2 {
            for (i, handle) in [left, right].into_iter().enumerate() {
                wait_for(handle, "rtc_idle");
                let input = &mut inputs[i];
                input["incoming_directory"] = json!(temp.directory(&format!("more{round}-{i}")));
                if round == 1 && i == 0 {
                    input["device"]["revision"] = json!("updated");
                    let out = temp.directory("updated");
                    std::fs::write(out.join("changes.mdbxsync"), b"updated").unwrap();
                    input["outgoing_directory"] = json!(out);
                }
                crate::request(input.clone()).unwrap();
            }
        }
        for handle in [left, right] {
            let dir = wait_for(handle, "received").received_directory.unwrap();
            if handle == right {
                assert_eq!(
                    std::fs::read(dir.join("changes.mdbxsync")).unwrap(),
                    b"updated"
                );
            }
            crate::request(json!({"operation":"acknowledge","handle":handle,"success":true}))
                .unwrap();
        }
        for handle in [left, right] {
            wait_for(handle, "rtc_idle");
            crate::request(json!({"operation":"cancel","handle":handle})).unwrap();
        }
    }
    for handle in [left, right] {
        wait_for(handle, if continuous { "cancelled" } else { "completed" });
        crate::request(json!({"operation":"release","handle":handle})).unwrap();
    }
    for (i, input) in inputs.iter_mut().enumerate() {
        input["operation"] = json!("rtc_start");
        input["rtc_continuous"] = json!(false);
        input["rtc"] = reconnect.clone();
        input["device"]["revision"] = json!("content");
        input["incoming_directory"] = json!(temp.directory(&format!("again{i}")));
        input["invitation"] = Value::Null;
        input["rtc_sent"] = json!("content");
        input["rtc_previous"] = json!("content");
    }
    for handle in negotiate(&mut inputs) {
        let progress = wait_for(handle, "completed");
        assert_eq!(progress.transferred, 0);
        assert!(progress.peer.is_none());
        crate::request(json!({"operation":"release","handle":handle})).unwrap();
    }
}

#[test]
fn expired_or_tampered_invitations_and_cancellation() {
    let _guard = serial_sessions();
    let temp = TestDirectory::new();
    let mut input = json!({"operation":"rtc_start","protocol":2,"rtc":{"mode":"manual"},
        "vault_id":"fixture","device":{"device_id":"left","name":"left","content_type":"vault",
        "revision":"pairing-only-v1","vault_content_version":2,"sync_mode":"bidirectional"},
        "incoming_directory":temp.directory("in"),"content_key":peering::random_key()});
    let outgoing = temp.directory("out");
    std::fs::write(outgoing.join("changes.mdbxsync"), b"pair").unwrap();
    input["outgoing_directory"] = json!(outgoing);
    let handle = start_fixture(&input);
    let code = wait_code(handle);
    input["incoming_directory"] = json!(temp.directory("remote"));
    input["invitation"] = json!(code.replacen(code.split(':').nth(2).unwrap(), "1", 1));
    assert_eq!(
        crate::request(input.clone()).unwrap_err(),
        "pairing_expired"
    );
    let mut tampered = code.into_bytes();
    let pos = tampered.len() - 6;
    tampered[pos] = if tampered[pos] == b'a' { b'b' } else { b'a' };
    input["invitation"] = json!(String::from_utf8(tampered).unwrap());
    let remote = start_fixture(&input);
    assert_eq!(wait_for(remote, "failed").error, Some("invalid_invitation"));
    crate::request(json!({"operation":"cancel","handle":handle})).unwrap();
    wait_for(handle, "cancelled");
    for id in [handle, remote] {
        crate::request(json!({"operation":"release","handle":id})).unwrap();
    }
}

#[test]
fn diagnostic_gathers_without_pairing_or_creating_a_vault() {
    let _guard = serial_sessions();
    let start =
        crate::request(json!({"operation":"rtc_test_ice","rtc":{"mode":"manual"}})).unwrap();
    let handle = start["handle"].as_u64().unwrap();
    let status = wait_for(handle, "completed");
    assert!(status.rtc_code.is_none() && status.peer.is_none());
    crate::request(json!({"operation":"release","handle":handle})).unwrap();
}

#[test]
fn relay_only_transfer_uses_an_authenticated_local_turn_server() {
    use webrtc::turn::{
        auth::{generate_auth_key, AuthHandler},
        relay::relay_static::RelayAddressGeneratorStatic,
        server::{
            config::{ConnConfig, ServerConfig},
            Server,
        },
        Error,
    };
    struct Fixture(String);
    impl AuthHandler for Fixture {
        fn auth_handle(
            &self,
            username: &str,
            realm: &str,
            _: std::net::SocketAddr,
        ) -> std::result::Result<Vec<u8>, Error> {
            Ok(generate_auth_key(username, realm, &self.0))
        }
    }
    let runtime = tokio::runtime::Builder::new_multi_thread()
        .worker_threads(2)
        .enable_all()
        .build()
        .unwrap();
    let password = peering::random_key();
    let start_server = || {
        runtime.block_on(async {
            let socket = tokio::net::UdpSocket::bind("127.0.0.1:0").await.unwrap();
            let address = socket.local_addr().unwrap();
            let server = Server::new(ServerConfig {
                conn_configs: vec![ConnConfig {
                    conn: Arc::new(socket),
                    relay_addr_generator: Box::new(RelayAddressGeneratorStatic {
                        relay_address: address.ip(),
                        address: address.ip().to_string(),
                        net: Arc::new(webrtc::util::vnet::net::Net::new(None)),
                    }),
                }],
                realm: "monica.invalid".into(),
                auth_handler: Arc::new(Fixture(password.clone())),
                channel_bind_timeout: Duration::ZERO,
                alloc_close_notify: None,
            })
            .await
            .unwrap();
            (server, address)
        })
    };
    let config = |address: std::net::SocketAddr| {
        json!({"mode":"manual", "turn":format!("turn:{address}?transport=udp"),
        "turn_user":"test", "turn_password":password, "relay_only":true})
    };
    {
        let (server, address) = start_server();
        let _guard = serial_sessions();
        let result =
            crate::request(json!({"operation":"rtc_test_ice", "rtc":config(address)})).unwrap();
        let handle = result["handle"].as_u64().unwrap();
        wait_for(handle, "completed");
        crate::request(json!({"operation":"release","handle":handle})).unwrap();
        runtime.block_on(server.close()).unwrap();
    }
    // A trusted pair must also work after changing the relay endpoint. Keep the
    // second listener independent of delayed datagrams from the cancelled session.
    let (server, address) = start_server();
    let (other, new_address) = start_server();
    exercise_pair_with_reconnect(config(address), config(new_address));
    runtime.block_on(other.close()).unwrap();
    runtime.block_on(server.close()).unwrap();
}

#[test]
fn unsafe_endpoints_fail_before_connecting() {
    for config in [
        json!({"mode":"ws","endpoint":"ws://example.com"}),
        json!({"mode":"dav","endpoint":"https://example.com/?token=bad"}),
        json!({"mode":"manual","relay_only":true}),
        json!({"mode":"manual","turn":"turn:example.com:3478?transport=tcp",
            "turn_user":"fixture","turn_password":"fixture"}),
        json!({"mode":"manual","stun":"turn:example.com"}),
    ] {
        assert!(crate::request(json!({"operation":"rtc_validate","rtc":config})).is_err());
    }
}
