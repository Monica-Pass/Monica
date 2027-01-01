"""Exercise Android's Rust client against loopback WebDAV and WebSocket fixtures."""
import asyncio
import base64
from http.server import BaseHTTPRequestHandler, HTTPServer
import os
from pathlib import Path
import secrets
import sys
from threading import Thread

from server import Mailbox


async def main():
    token = secrets.token_urlsafe(32)
    basic = base64.b64encode(f"fixture:{token}".encode()).decode()
    files = {}

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def exchange(self):
            body = b""
            if self.headers.get("Authorization") != f"Basic {basic}":
                self.send_error(401)
                return
            if self.command == "PUT":
                length = int(self.headers["Content-Length"])
                assert 38 <= length <= 32768
                tag = '"' + secrets.token_hex(8) + '"'
                files[self.path] = (tag, self.rfile.read(length))
                self.send_response(201)
                self.send_header("ETag", tag)
            elif self.path not in files:
                self.send_error(404)
                return
            elif self.command == "GET":
                _, body = files[self.path]
                self.send_response(200)
            elif self.headers.get("If-Match") == files[self.path][0]:
                del files[self.path]
                self.send_response(204)
            else:
                self.send_error(412)
                return
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        do_PUT = do_GET = do_DELETE = exchange

    root = Path(__file__).resolve().parents[2]
    crate = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "Monica for Android" / "rust-lan-sync"
    box = Mailbox(token)
    async with box.listen("127.0.0.1", 18765):
        with HTTPServer(("127.0.0.1", 18764), Handler) as http:
            Thread(target=http.serve_forever, daemon=True).start()
            try:
                process = await asyncio.create_subprocess_exec(
                    "cargo", "test", "--locked", "assisted_pair_and_reconnect", "--", "--ignored",
                    cwd=crate, env=dict(os.environ, RTC_FIXTURE_TOKEN=token))
                if await process.wait():
                    raise SystemExit(process.returncode)
                assert not files and not box.messages, "unconsumed signaling envelopes"
            finally:
                http.shutdown()


if __name__ == "__main__":
    asyncio.run(main())
