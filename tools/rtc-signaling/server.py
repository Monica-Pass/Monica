"""Single-process mailbox for encrypted WebRTC offers and answers."""
import asyncio
import hmac
import json
import os
import re
import time
from collections import deque
from http import HTTPStatus

from websockets.asyncio.server import serve
from websockets.exceptions import ConnectionClosed

TTL = 180
MAX_SLOTS = 512
MAX_CONNECTIONS = 128
SLOT = re.compile(r"[A-Za-z0-9_-]{43}")
BODY = re.compile(r"[A-Za-z0-9_-]{38,32768}")


class Mailbox:
    def __init__(self, token):
        if not re.fullmatch(r"[A-Za-z0-9_-]{32,256}", token):
            raise ValueError("Set RTC_TOKEN to a random URL-safe token of 32–256 characters")
        self.authorization = ("Bearer " + token).encode()
        self.messages = {}
        self.changed = asyncio.Condition()
        self.requests = deque()
        self.active = 0

    def authorize(self, connection, request):
        if request.path != "/rtc":
            return connection.respond(HTTPStatus.NOT_FOUND, "Unknown path\n")
        values = request.headers.get_all("Authorization")
        if len(values) != 1 or not hmac.compare_digest(values[0].encode(errors="replace"), self.authorization):
            return connection.respond(HTTPStatus.UNAUTHORIZED, "Unauthorized\n")
        now = time.monotonic()
        while self.requests and self.requests[0] <= now - 60:
            self.requests.popleft()
        if len(self.requests) >= 600 or self.active >= MAX_CONNECTIONS:
            return connection.respond(HTTPStatus.TOO_MANY_REQUESTS, "Busy\n")
        self.requests.append(now)

    def expire(self):
        now = time.monotonic()
        for slot, (deadline, _) in list(self.messages.items()):
            if deadline <= now:
                del self.messages[slot]

    async def exchange(self, slot, data):
        async with self.changed:
            self.expire()
            if data is not None:
                if slot not in self.messages and len(self.messages) >= MAX_SLOTS:
                    return "busy"
                self.messages[slot] = (time.monotonic() + TTL, data)
                self.changed.notify_all()
                return "ok"
            try:
                async with asyncio.timeout(20):
                    await self.changed.wait_for(lambda: slot in self.messages)
            except TimeoutError:
                return ""
            deadline, message = self.messages.pop(slot)
            return message if deadline > time.monotonic() else ""

    async def handle(self, socket):
        if self.active >= MAX_CONNECTIONS:
            await socket.close(1013)
            return
        self.active += 1
        try:
            async with asyncio.timeout(5):
                raw = await socket.recv()
            if not isinstance(raw, str):
                raise ValueError()
            obj = json.loads(raw)
            if not isinstance(obj, dict) or obj.keys() != {"slot", "data"}:
                raise ValueError()
            slot, data = obj["slot"], obj["data"]
            if not isinstance(slot, str) or not SLOT.fullmatch(slot):
                raise ValueError()
            if data is not None and (not isinstance(data, str) or not BODY.fullmatch(data)):
                raise ValueError()
            # A cancelled reader must not consume the next invitation.
            exchange = asyncio.create_task(self.exchange(slot, data))
            closed = asyncio.create_task(socket.wait_closed())
            try:
                done, _ = await asyncio.wait((exchange, closed), return_when=asyncio.FIRST_COMPLETED)
                if exchange in done:
                    await socket.send(exchange.result())
            finally:
                exchange.cancel()
                closed.cancel()
                await asyncio.gather(exchange, closed, return_exceptions=True)
        except (TimeoutError, ValueError, RecursionError):
            await socket.close(1008)
        except ConnectionClosed:
            pass
        finally:
            self.active -= 1

    def listen(self, host, port, **options):
        return serve(self.handle, host, port, process_request=self.authorize,
                     compression=None, max_size=33024, max_queue=2,
                     open_timeout=5, close_timeout=2, server_header=None, **options)


async def main():
    box = Mailbox(os.environ.get("RTC_TOKEN", ""))
    async with box.listen(os.environ.get("RTC_BIND", "127.0.0.1"), 8765):
        while True:
            await asyncio.sleep(1)
            box.expire()


if __name__ == "__main__":
    asyncio.run(main())
