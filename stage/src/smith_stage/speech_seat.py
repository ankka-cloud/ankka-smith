"""A seat in a speech venue, by the routes the stand-in venue has for seats."""

import asyncio
import contextlib
import json
from collections.abc import Callable
from typing import Any
from urllib.parse import urlsplit

import httpx


class SpeechSeat:
    """Somebody who sits there for as long as the block lasts. `heard` is what they heard."""

    def __init__(self, seats: str, meeting: str, name: str) -> None:
        self.name = name
        self.heard: list[dict[str, Any]] = []
        self.ids: list[str] = []
        """Its ids, the last first known last: a venue that was restarted gives it another."""
        self.listeners: list[Callable[[dict[str, Any]], None]] = []
        self._key = ""
        self._http = httpx.AsyncClient(base_url=f"{seats}/meetings/{meeting}", timeout=None)
        self._reading: asyncio.Task[None] | None = None

    @property
    def id(self) -> str:
        return self.ids[-1]

    async def __aenter__(self) -> "SpeechSeat":
        seated = asyncio.get_running_loop().create_future()
        self._reading = asyncio.create_task(self._read(seated))
        try:
            async with asyncio.timeout(10):
                await seated
        except BaseException:
            await self.__aexit__()
            raise
        return self

    async def __aexit__(self, *_: object) -> None:
        if self._reading:
            self._reading.cancel()
            await asyncio.gather(self._reading, return_exceptions=True)
        await self._http.aclose()

    async def _read(self, seated: asyncio.Future[None]) -> None:
        try:
            async with self._http.stream("GET", "/sit", params={"name": self.name}) as answer:
                answer.raise_for_status()
                async for line in answer.aiter_lines():
                    if line.startswith("data:"):
                        told = json.loads(line.removeprefix("data:"))
                        if "key" in told:
                            self.ids.append(told["seat"])
                            self._key = told["key"]
                            if not seated.done():
                                seated.set_result(None)
                        else:
                            self.heard.append(told)
                            for listener in self.listeners:
                                listener(told)
        except httpx.HTTPError as e:
            if not seated.done():
                seated.set_exception(e)

    async def ended(self) -> None:
        """Until the venue has nothing more to tell it."""
        await asyncio.wait([self._reading])

    async def say(self, words: str, **how: Any) -> str:
        """Says it, for as long as it takes, and answers the id the venue heard it under."""
        asked = {k: str(v).lower() for k, v in how.items()}
        answer = await self._ask("POST", "/say", content=words, params=asked)
        return answer.json()["utterance"]

    async def leave(self) -> None:
        with contextlib.suppress(httpx.HTTPError):
            await self._ask("DELETE", "")

    async def echo(self) -> None:
        await self._ask("PUT", "/echo")

    async def _ask(self, method: str, what: str, **more: Any) -> httpx.Response:
        key = {"authorization": f"Bearer {self._key}"}
        answer = await self._http.request(method, f"/seats/{self.id}{what}", headers=key, **more)
        answer.raise_for_status()
        return answer


def parts(address: str) -> tuple[str, str]:
    """Where a stand-in venue's own routes are, and the meeting, from a meeting's address."""
    at = urlsplit(address)
    venue, _, meeting = at.path.rpartition("/meetings/")
    if at.scheme not in ("ws", "wss") or not meeting or "/" in meeting:
        raise ValueError(f"{address} is not ws://<host>/meetings/<meeting>")
    return f"{'https' if at.scheme == 'wss' else 'http'}://{at.netloc}{venue}", meeting
