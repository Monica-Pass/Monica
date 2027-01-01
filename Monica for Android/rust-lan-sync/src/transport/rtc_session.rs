use super::*;

// Keep a manually negotiated connection alive after the empty enrollment
// exchange. The application must explicitly authorize and supply each snapshot.
pub(crate) fn run_session(
    wire: impl Read + Write + 'static,
    prepared: Prepared,
    job: &Job,
    host: bool,
    key: &[u8; 32],
    incoming: &mut PathBuf,
    previous: Option<String>,
) -> Result<()> {
    let mut digits = String::new();
    let mut channel = Channel::open(Box::new(wire), key, !host, job, 2, Some(&mut digits))?;
    if prepared.expected_device.is_none() {
        job.update(|p| {
            p.phase = "rtc_verify";
            p.rtc_check = Some(digits);
        });
        let deadline = Instant::now() + Duration::from_secs(180);
        while !job.rtc.confirmed.load(Ordering::Acquire) {
            job.check()?;
            if Instant::now() >= deadline {
                return Err("pairing_expired");
            }
            std::thread::sleep(Duration::from_millis(50));
        }
        job.update(|p| {
            p.rtc_check = None;
            p.phase = "confirming";
        });
        channel.send(b"confirmed")?;
        if channel.receive_with_timeout(Duration::from_secs(180))? != b"confirmed" {
            return Err("pairing_rejected");
        }
    }
    // Skip exporting files on an idle automatic reconnect only when both
    // authenticated peers agree on the revisions and the shared schedule.
    if let Some(expected) = &prepared.expected_device {
        let local = prepared.device.as_ref().ok_or("invalid_device")?;
        let hello =
            serde_json::to_vec(&(local, previous.as_deref())).map_err(|_| "invalid_device")?;
        channel.send(&hello)?;
        let (remote, seen): (peering::DeviceHello, Option<String>) =
            serde_json::from_slice(&channel.receive()?).map_err(|_| "invalid_device")?;
        remote.validate()?;
        if remote.device_id != *expected || remote.pair_id != local.pair_id {
            return Err("different_device");
        }
        if previous.as_ref() == Some(&remote.revision)
            && seen.as_ref() == Some(&local.revision)
            && remote.settings_version == local.settings_version
            && remote.settings_writer == local.settings_writer
        {
            channel.stream.flush().map_err(|_| "connection_closed")?;
            return Ok(());
        }
    }
    let enrollment = prepared.expected_device.is_none();
    let last_sent = prepared
        .device
        .as_ref()
        .ok_or("invalid_device")?
        .revision
        .clone();
    exchange(&mut channel, prepared, job, host, key)?;
    if enrollment {
        let trusted = {
            let progress = job.progress.lock().map_err(|_| "unavailable")?;
            let peer = progress.peer.as_ref().ok_or("invalid_device")?;
            peering::secret_key(&peer.pairing.trusted_key)?
        };
        let next = await_snapshot(job, "rtc_ready", SESSION_TTL)?;
        *incoming = next.incoming.clone();
        channel.send(b"ready")?;
        if channel.receive_with_timeout(SESSION_TTL)? != b"ready" {
            return Err("invalid_receipt");
        }
        let revision = next
            .device
            .as_ref()
            .ok_or("invalid_device")?
            .revision
            .clone();
        exchange(&mut channel, next, job, host, &trusted)?;
        continue_manual(&mut channel, job, host, &trusted, incoming, revision)?;
    } else {
        continue_manual(&mut channel, job, host, key, incoming, last_sent)?;
    }
    channel.stream.flush().map_err(|_| "connection_closed")
}

fn await_snapshot(job: &Job, phase: &'static str, wait: Duration) -> Result<Prepared> {
    job.update(|p| p.phase = phase);
    let deadline = Instant::now() + wait;
    loop {
        job.check()?;
        if Instant::now() >= deadline {
            return Err("merge_timeout");
        }
        let next = job.rtc.next.lock().map_err(|_| "unavailable")?.take();
        if let Some(next) = next {
            job.applied.store(0, Ordering::Release);
            job.update(|p| {
                p.received_directory = None;
                p.transferred = 0;
                p.resumed = 0;
                p.total = 0;
            });
            return Ok(next);
        }
        std::thread::sleep(Duration::from_millis(50));
    }
}

// A manual session can carry further snapshots only while both apps opt in.
// Keep the original authenticated key and re-check identity before each round.
fn continue_manual(
    channel: &mut Channel<'_>,
    job: &Job,
    host: bool,
    key: &[u8; 32],
    incoming: &mut PathBuf,
    mut last_sent: String,
) -> Result<()> {
    let continuous = job.rtc.continuous.load(Ordering::Acquire);
    channel.send(&[u8::from(continuous)])?;
    if channel.receive()? != [1] || !continuous {
        return Ok(());
    }
    loop {
        let prior = job
            .progress
            .lock()
            .map_err(|_| "unavailable")?
            .peer
            .as_ref()
            .ok_or("invalid_device")?
            .device
            .clone();
        let wait = SESSION_TTL + Duration::from_secs(prior.interval_seconds.into());
        let next = await_snapshot(job, "rtc_idle", wait)?;
        *incoming = next.incoming.clone();
        let local = next.device.as_ref().ok_or("invalid_device")?;
        let changed = local.revision != last_sent
            || local.settings_version != prior.settings_version
            || local.settings_writer != prior.settings_writer;
        channel.send(&[u8::from(changed)])?;
        let other = channel.receive_with_timeout(wait)?;
        if other == [0] && !changed {
            continue;
        }
        if other != [0] && other != [1] {
            return Err("invalid_receipt");
        }
        last_sent.clone_from(&local.revision);
        exchange(channel, next, job, host, key)?;
    }
}
