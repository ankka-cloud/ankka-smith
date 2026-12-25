"""The text venue: it holds seats, and gives each what is said from the moment it joined."""

import asyncio
import contextlib
import json
import secrets
import sys
import uuid
from collections.abc import Callable
from dataclasses import dataclass, field
from datetime import UTC, datetime
from typing import Any

import httpx

AGAIN = 0.5
"""How long to wait before a smith that did not answer is tried again, in seconds."""


def now() -> str:
    return datetime.now(UTC).isoformat()


@dataclass
class Heard:
    """What reaches a seat: what somebody said in the meeting, or what the smith said."""

    speaker: str
    words: str
    said: dict[str, Any] | None = None


@dataclass
class Seat:
    id: str
    name: str
    key: str = field(default_factory=secrets.token_urlsafe, repr=False)
    """What it takes to speak from the seat. Its id is known to everybody present."""
    inbox: asyncio.Queue[Heard] = field(default_factory=asyncio.Queue)


class Venue:
    """One meeting's venue. It is told what the smith says to the meeting or to one seat."""

    def __init__(self, smith: str, key: str, meeting: str, patience: float = 30) -> None:
        self.meeting = meeting
        self.seats: dict[str, Seat] = {}
        self.last = 0
        self.listeners: list[Callable[[dict[str, Any]], None]] = []
        self.patience = patience
        self._http = httpx.AsyncClient(
            base_url=f"{smith}/venue/meetings/{meeting}",
            headers={"authorization": f"Bearer {key}"},
            timeout=10,
        )
        self._following: asyncio.Task[None] | None = None

    async def __aenter__(self) -> "Venue":
        self._following = asyncio.create_task(self._follow())
        return self

    async def __aexit__(self, *_: object) -> None:
        for seat in list(self.seats.values()):
            with contextlib.suppress(httpx.HTTPError):
                await self.leave(seat)
        if self._following:
            self._following.cancel()
            with contextlib.suppress(asyncio.CancelledError):
                await self._following
        await self._http.aclose()

    async def join(self, name: str) -> Seat:
        seat = Seat(f"s-{uuid.uuid4()}", name)
        await self._send("PUT", f"/seats/{seat.id}", {"name": name})
        self.seats[seat.id] = seat
        return seat

    async def leave(self, seat: Seat) -> None:
        self.seats.pop(seat.id, None)
        await self._http.delete(f"/seats/{seat.id}")

    async def say(self, seat: Seat, words: str) -> str:
        """Says it from a seat, and answers the utterance's id."""
        utterance = f"u-{uuid.uuid4()}"
        await self.send(seat, utterance, words)
        return utterance

    async def send(self, seat: Seat, utterance: str, words: str) -> None:
        body = {"utterance": utterance, "seat": seat.id, "at": now(), "words": words}
        await self._send("POST", "/utterances", body)
        for other in self.seats.values():
            if other is not seat:
                other.inbox.put_nowait(Heard(seat.name, words))

    async def _send(self, method: str, path: str, body: dict[str, Any]) -> None:
        """Sent again while the smith is away: the same id is heard once."""
        until = asyncio.get_running_loop().time() + self.patience
        while True:
            try:
                answer = await self._http.request(method, path, json=body)
                if answer.status_code < 500:
                    answer.raise_for_status()
                    return
            except httpx.TransportError:
                if asyncio.get_running_loop().time() > until:
                    raise
            else:
                if asyncio.get_running_loop().time() > until:
                    answer.raise_for_status()
            await asyncio.sleep(AGAIN)

    async def _follow(self) -> None:
        """What the smith says, reopened from the last number received whenever it ends."""
        while True:
            with contextlib.suppress(httpx.HTTPError):
                await self._said()
            await asyncio.sleep(AGAIN)

    async def _said(self) -> None:
        quiet = httpx.Timeout(10, read=60)
        after = {"after": self.last}
        async with self._http.stream("GET", "/said", params=after, timeout=quiet) as answer:
            answer.raise_for_status()
            async for line in answer.aiter_lines():
                if line.startswith("data:") and (data := line.removeprefix("data:").strip()):
                    try:
                        said = json.loads(data)
                        if "number" in said:
                            self._give(said)
                    except (ValueError, KeyError, TypeError) as e:
                        # One that cannot be read is passed over: those after it are still to come.
                        print(f"what the smith said could not be read: {e!r}", file=sys.stderr)

    def _give(self, said: dict[str, Any]) -> None:
        if said["number"] <= self.last:
            return
        self.last = said["number"]
        for listener in self.listeners:
            listener(said)
        to = said["to"]
        for seat in self.seats.values():
            if to == "meeting" or to["seat"] == seat.id:
                seat.inbox.put_nowait(Heard("the smith", said["words"], said))
