"""The edge's side of the interface with a speech venue: one stream, and what comes over it."""

import asyncio
import contextlib
import json
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Any

from websockets.asyncio.client import ClientConnection, connect
from websockets.exceptions import ConnectionClosed, InvalidHandshake, InvalidURI
from websockets.typing import Subprotocol

PROTOCOL = "ankka.venue.v1"

PING_EVERY, PONG_WITHIN = 10, 20
"""A venue that has sent nothing for the two together, not even a pong, is gone. In seconds."""

ANSWERS_WITHIN = 10
"""How long the venue may take to give a seat or refuse one, in seconds."""

NO_SEAT = {
    "held": "the smith already has a seat in that meeting",
    "closed": "the address names no meeting, or the meeting is over",
    "not-admitted": "nobody let the smith in",
}


class NoSeat(Exception):
    """The venue gave the smith no seat. It says why in one line the convener can read."""


class Broken(Exception):
    """What the venue sent is not what the interface says."""


@dataclass(frozen=True)
class Seat:
    id: str
    name: str
    since: str

    @property
    def voucher(self) -> str:
        """The same for as long as whoever sits there stays, and never again after."""
        return f"{self.id}@{self.since}"


@dataclass(frozen=True)
class Joined:
    seat: Seat


@dataclass(frozen=True)
class Left:
    seat: str


@dataclass(frozen=True)
class Began:
    """A seat began to speak."""


@dataclass(frozen=True)
class Heard:
    utterance: str
    seat: str | None
    words: str
    unclear: bool
    began: str
    ended: str


@dataclass(frozen=True)
class Spoken:
    speech: str
    state: str
    characters: int
    why: str | None
    at: str


@dataclass(frozen=True)
class Removed:
    pass


@dataclass(frozen=True)
class Closed:
    pass


Frame = Joined | Left | Began | Heard | Spoken | Removed | Closed


class Venue:
    """The smith's seat in one meeting. Leaving the block gives it up."""

    def __init__(self, stream: ClientConnection, seats: list[Seat]) -> None:
        self.seats = seats
        self._stream = stream
        self._sending: asyncio.Queue[dict[str, Any]] = asyncio.Queue()
        self._sender = asyncio.create_task(self._send_all())

    def speak(self, speech: str, words: str, marked: str, wait: float) -> None:
        self._tell(type="speak", speech=speech, words=words, marked=marked, wait=wait)

    def stop(self, speech: str) -> None:
        self._tell(type="stop", speech=speech)

    def _tell(self, **frame: Any) -> None:
        """In the order it is told, and never held up by whoever tells it."""
        self._sending.put_nowait(frame)

    async def _send_all(self) -> None:
        with contextlib.suppress(ConnectionClosed):
            while True:
                await self._stream.send(json.dumps(await self._sending.get()))

    async def frames(self) -> AsyncIterator[Frame]:
        """Until the stream ends. A frame of a type the edge does not know is passed over."""
        with contextlib.suppress(ConnectionClosed):
            async for sent in self._stream:
                if isinstance(sent, bytes):
                    # Sound, or something else that is not words. It goes nowhere.
                    await self._stream.close(1003)
                    return
                if frame := understood(sent):
                    yield frame

    async def leave(self) -> None:
        self._sender.cancel()
        with contextlib.suppress(ConnectionClosed, TimeoutError):
            async with asyncio.timeout(2):
                await self._stream.send(json.dumps({"type": "leave"}))
                await self._stream.close()


class _Straight(connect):
    """A venue is where its address says: what is sent to it, the key too, follows no redirect."""

    def process_redirect(self, exc: Exception) -> Exception | str:
        return exc


async def join(address: str, key: str, name: str, participant: str) -> Venue:
    """Takes the smith's seat in the meeting at an address, or says why there is none."""
    try:
        stream = await _Straight(
            f"{address}/participant",
            subprotocols=[Subprotocol(PROTOCOL)],
            additional_headers={"authorization": f"Bearer {key}"},
            open_timeout=ANSWERS_WITHIN,
            ping_interval=PING_EVERY,
            ping_timeout=PONG_WITHIN,
            close_timeout=1,
        )
    except (OSError, TimeoutError, InvalidHandshake, InvalidURI) as e:
        raise NoSeat("the venue could not be reached") from e
    try:
        if stream.subprotocol != PROTOCOL:
            raise NoSeat("the venue does not speak the smith's interface")
        await stream.send(json.dumps({"type": "join", "name": name, "participant": participant}))
        async with asyncio.timeout(ANSWERS_WITHIN):
            first = await stream.recv()
        return Venue(stream, admitted(first))
    except BaseException as e:
        await stream.close()
        if isinstance(e, ConnectionClosed | TimeoutError | Broken):
            raise NoSeat("the venue did not answer as the interface says") from e
        raise


def admitted(first: str | bytes) -> list[Seat]:
    """The seats of the venue's first frame, which gives the smith one or refuses it."""
    sent = _object(first)
    match sent.get("type"):
        case "hello":
            own = _of(sent, "seat", str)
            return [s for s in map(_seat, _of(sent, "seats", list)) if s.id != own]
        case "refused":
            why = _of(sent, "why", str)
            raise NoSeat(NO_SEAT.get(why, "the venue refused the smith"))
    raise Broken("the first frame is neither hello nor refused")


def understood(text: str) -> Frame | None:
    sent = _object(text)
    match sent.get("type"):
        case "seat.joined":
            return Joined(_seat(sent))
        case "seat.left":
            return Left(_of(sent, "seat", str))
        case "speech.began":
            return Began()
        case "heard":
            return Heard(
                _of(sent, "utterance", str),
                None if sent.get("seat") is None else _of(sent, "seat", str),
                _of(sent, "words", str),
                _of(sent, "unclear", bool),
                _of(sent, "began", str),
                _of(sent, "ended", str),
            )
        case "spoken":
            why = None if sent.get("why") is None else _of(sent, "why", str)
            state, characters = _of(sent, "state", str), _of(sent, "characters", int)
            return Spoken(_of(sent, "speech", str), state, characters, why, _of(sent, "at", str))
        case "removed":
            return Removed()
        case "closed":
            return Closed()
    return None


def _object(text: str | bytes) -> dict[str, Any]:
    try:
        sent = json.loads(text) if isinstance(text, str) else None
    except ValueError as e:
        raise Broken("a frame is not JSON") from e
    if not isinstance(sent, dict):
        raise Broken("a frame is not one JSON object")
    return sent


def _seat(sent: Any) -> Seat:
    if not isinstance(sent, dict):
        raise Broken("a seat is not a JSON object")
    return Seat(_of(sent, "seat", str), _of(sent, "name", str), _of(sent, "since", str))


def _of(sent: dict[str, Any], name: str, kind: type) -> Any:
    value = sent.get(name)
    if not isinstance(value, kind):
        # Never what was sent: it may be somebody's words.
        raise Broken(f"{name} of a {sent.get('type', 'seat')} is not {kind.__name__}")
    return value
