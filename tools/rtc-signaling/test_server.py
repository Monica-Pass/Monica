import asyncio
import json
import secrets
import unittest

from websockets.asyncio.client import connect
from websockets.exceptions import ConnectionClosedError, InvalidStatus

from server import Mailbox


class MailboxTests(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.token = secrets.token_urlsafe(32)
        self.box = Mailbox(self.token)
        self.server = await self.box.listen("127.0.0.1", 0)
        self.url = f"ws://127.0.0.1:{self.server.sockets[0].getsockname()[1]}/rtc"
        self.slot = secrets.token_urlsafe(32)

    async def asyncTearDown(self):
        self.server.close()
        await self.server.wait_closed()

    async def request(self, data, token=None):
        headers = {"Authorization": "Bearer " + (token or self.token)}
        async with connect(self.url, additional_headers=headers, proxy=None) as client:
            await client.send(json.dumps({"slot": self.slot, "data": data}))
            return await asyncio.wait_for(client.recv(), 3)

    async def test_read_once_and_expire(self):
        value = secrets.token_urlsafe(200)
        pending = asyncio.create_task(self.request(None))
        await asyncio.sleep(0.05)
        self.assertEqual("ok", await self.request(value))
        self.assertEqual(value, await pending)
        self.assertFalse(self.box.messages)
        self.box.messages[self.slot] = (0, value)
        self.box.expire()
        self.assertFalse(self.box.messages)

    async def test_reject_bad_token_and_invalid_messages(self):
        with self.assertRaises(InvalidStatus) as rejected:
            await self.request(None, "invalid")
        self.assertEqual(401, rejected.exception.response.status_code)
        with self.assertRaises(ConnectionClosedError):
            await self.request("invalid")
        self.assertFalse(self.box.messages)
