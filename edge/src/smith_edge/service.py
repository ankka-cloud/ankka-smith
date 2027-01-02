"""What the edge calls at the smith's service. The service decides; the edge asks and passes on."""

import asyncio
import contextlib
import json
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Any
from urllib.parse import quote

import httpx

from smith_edge.venue import Heard, Seat, Spoken

AGAIN = 0.5
"""How long to wait before a service that did not answer is asked again, in seconds."""

RENEWS_EVERY = 2.0
GIVES_UP_AFTER = 15.0
"""A service that has not renewed the hold for this long may have given the seat to another."""

UNNAMED = "unnamed"
"""The seat the service keeps for words the venue cannot say the seat of."""


class HoldLost(Exception):
    """The meeting's seat is no longer this edge's: another has it, or the meeting ended."""


@dataclass(frozen=True)
class Wanted:
    meeting: str
    address: str
    name: str


@dataclass(frozen=True)
class Said:
    """Something the smith said. Its words are held for as long as it takes to pass them on."""

    number: int
    to_meeting: bool
    kind: str
    speech: str
    words: str
    marked: str


class Service:
    def __init__(self, address: str, key: str, edge: str) -> None:
        self.edge = edge
        self._http = httpx.AsyncClient(
            base_url=f"{address.rstrip('/')}/venue",
            headers={"authorization": f"Bearer {key}"},
            timeout=10,
        )

    async def __aenter__(self) -> "Service":
        return self

    async def __aexit__(self, *_: object) -> None:
        await self._http.aclose()

    async def _send(self, method: str, path: str, body: Any = None, **more: Any) -> httpx.Response:
        """Sent again until the service answers: every call here does the same when done twice."""
        while True:
            with contextlib.suppress(httpx.TransportError):
                answer = await self._http.request(method, path, json=body, **more)
                if answer.status_code < 500:
                    return answer
            await asyncio.sleep(AGAIN)

    # ── Finding and holding a meeting ──────────────────────────────────────

    async def wanted(self, wait: int = 10) -> list[Wanted]:
        patient = httpx.Timeout(10, read=wait + 10)
        answer = await self._send("GET", "/wanted", params={"wait": wait}, timeout=patient)
        answer.raise_for_status()
        return [Wanted(w["meeting"], w["address"], w["name"]) for w in answer.json()]

    async def take(self, meeting: str) -> int | None:
        """The number of the last saying not to be spoken, or nothing when the seat is not given."""
        answer = await self._send("POST", f"{_at(meeting)}/edge", {"edge": self.edge})
        if answer.status_code in (404, 409):
            return None
        answer.raise_for_status()
        return answer.json()["after"]

    async def keep(self, meeting: str) -> None:
        """Renews the hold for as long as it is this edge's. It ends only by raising HoldLost."""
        loop = asyncio.get_running_loop()
        renewed = loop.time()
        while True:
            try:
                async with asyncio.timeout_at(renewed + GIVES_UP_AFTER):
                    answer = await self._send("PUT", f"{_at(meeting)}/edge/{self.edge}")
            except TimeoutError as e:
                raise HoldLost("the service has not answered") from e
            if answer.is_error:
                raise HoldLost(f"the service answered {answer.status_code}")
            renewed = loop.time()
            await asyncio.sleep(RENEWS_EVERY)

    async def give_up(self, meeting: str, why: str) -> None:
        await self._send("DELETE", f"{_at(meeting)}/edge/{self.edge}", params={"why": why})

    async def refused(self, meeting: str, why: str) -> None:
        await self._send("POST", f"{_at(meeting)}/edge/{self.edge}/refused", {"why": why})

    # ── What the venue tells ───────────────────────────────────────────────

    async def seats(self, meeting: str, seats: list[Seat], at: str) -> bool:
        """Whether the service took them. It does not from an edge that has not the seat."""
        here = [{"seat": s.id, "name": s.name, "voucher": s.voucher} for s in seats]
        body = {"edge": self.edge, "at": at, "seats": here}
        return (await self._send("PUT", f"{_at(meeting)}/seats", body)).is_success

    async def joined(self, meeting: str, seat: Seat) -> bool:
        body = {"name": seat.name, "voucher": seat.voucher}
        return (await self._send("PUT", f"{_at(meeting)}/seats/{_part(seat.id)}", body)).is_success

    async def left(self, meeting: str, seat: str) -> None:
        await self._send("DELETE", f"{_at(meeting)}/seats/{_part(seat)}")

    async def heard(self, meeting: str, heard: Heard) -> bool:
        body = {
            "utterance": heard.utterance,
            "seat": heard.seat or UNNAMED,
            "words": heard.words,
            "unclear": heard.unclear,
            "began": heard.began,
            "at": heard.ended,
        }
        return (await self._send("POST", f"{_at(meeting)}/utterances", body)).is_success

    async def spoken(self, meeting: str, number: int, spoken: Spoken) -> None:
        why = {"why": spoken.why} if spoken.why else {}
        told = {"state": spoken.state, "characters": spoken.characters, "at": spoken.at, **why}
        body = {"edge": self.edge, **told}
        await self._send("PUT", f"{_at(meeting)}/said/{number}/spoken", body)

    # ── What the smith says ────────────────────────────────────────────────

    async def said(self, meeting: str, after: int) -> AsyncIterator[Said]:
        """Everything it says from a number on, opened again from there whenever the stream ends."""
        quiet = httpx.Timeout(10, read=60)
        while True:
            with contextlib.suppress(httpx.TransportError):
                async with self._http.stream(
                    "GET", f"{_at(meeting)}/said", params={"after": after}, timeout=quiet
                ) as answer:
                    if answer.is_success:
                        async for line in answer.aiter_lines():
                            said = _said(line)
                            if said and said.number > after:
                                after = said.number
                                yield said
            await asyncio.sleep(AGAIN)


def _said(line: str) -> Said | None:
    if not line.startswith("data:") or not (data := line.removeprefix("data:").strip()):
        return None
    said = json.loads(data)
    return Said(
        said["number"],
        said["to"] == "meeting",
        said["kind"],
        said["speech"],
        said["words"],
        said["marked"],
    )


def _at(meeting: str) -> str:
    return f"/meetings/{_part(meeting)}"


def _part(id: str) -> str:
    """An id as one part of a path, whatever a venue made it of."""
    return quote(id, safe="")
