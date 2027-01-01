use std::{
    io::{self, Read, Write},
    sync::Arc,
    time::Duration,
};
use tokio::{
    runtime::Handle,
    sync::mpsc,
    time::{sleep, timeout},
};
use webrtc::data_channel::{data_channel_state::RTCDataChannelState, RTCDataChannel};

// Keep SCTP messages below the callback limit. Noise sees the same byte stream
// as LAN, including partial frames, and bounds its own read/write deadlines.
const PART: usize = 12 * 1024;
pub(crate) struct Wire {
    channel: Arc<RTCDataChannel>,
    runtime: Handle,
    inbox: mpsc::Receiver<Vec<u8>>,
    pending: io::Cursor<Vec<u8>>,
}

impl Wire {
    pub(super) fn new(channel: Arc<RTCDataChannel>) -> Self {
        let (tx, inbox) = mpsc::channel(32);
        channel.on_message(Box::new(move |message| {
            let tx = tx.clone();
            Box::pin(async move {
                if message.is_string || message.data.len() > PART {
                    let _ = tx.send(Vec::new()).await;
                } else {
                    let _ = tx.send(message.data.to_vec()).await;
                }
            })
        }));
        Self {
            channel,
            runtime: Handle::current(),
            inbox,
            pending: io::Cursor::default(),
        }
    }

    pub(crate) fn finish(&self) {
        self.runtime.block_on(async {
            let _ = timeout(Duration::from_secs(2), async {
                while self.channel.buffered_amount().await > 0 {
                    sleep(Duration::from_millis(10)).await;
                }
            })
            .await;
        });
    }
}

impl Read for Wire {
    fn read(&mut self, bytes: &mut [u8]) -> io::Result<usize> {
        if self.pending.position() as usize == self.pending.get_ref().len() {
            let message = self.runtime.block_on(timeout_read(&mut self.inbox));
            match message {
                Ok(Some(data)) => self.pending = io::Cursor::new(data),
                Err(_) if self.channel.ready_state() == RTCDataChannelState::Open => {
                    return Err(io::ErrorKind::TimedOut.into())
                }
                _ => return Ok(0),
            }
        }
        self.pending.read(bytes)
    }
}

async fn timeout_read(
    rx: &mut mpsc::Receiver<Vec<u8>>,
) -> std::result::Result<Option<Vec<u8>>, tokio::time::error::Elapsed> {
    timeout(Duration::from_millis(200), rx.recv()).await
}

impl Write for Wire {
    fn write(&mut self, bytes: &[u8]) -> io::Result<usize> {
        let count = PART.min(bytes.len());
        self.runtime.block_on(async {
            if self.channel.buffered_amount().await > 512 * 1024 {
                sleep(Duration::from_millis(10)).await;
                return Err(io::ErrorKind::WouldBlock.into());
            }
            // A timed-out SCTP write may already have sent bytes. Abort instead of retrying.
            timeout(
                Duration::from_secs(2),
                self.channel.send(&bytes[..count].to_vec().into()),
            )
            .await
            .map_err(|_| io::ErrorKind::BrokenPipe)?
            .map_err(|_| io::ErrorKind::BrokenPipe.into())
        })
    }
    fn flush(&mut self) -> io::Result<()> {
        self.finish();
        Ok(())
    }
}
