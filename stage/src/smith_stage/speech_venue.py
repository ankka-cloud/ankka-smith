"""The stand-in speech venue. It keeps the interface towards the smith and carries no sound: what a
seat says is given to it as words, as if it had heard them."""

import asyncio
import contextlib
import json
import secrets
import sys
import uuid
from collections import deque
from collections.abc import AsyncIterator, Callable
from dataclasses import dataclass, field
from functools import partial
from typing import Any

from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import JSONResponse, Response, StreamingResponse
from starlette.routing import Route, WebSocketRoute
from starlette.websockets import WebSocket, WebSocketDisconnect

from smith_stage import marks
from smith_stage.frames import (
    AGAIN,
    ASKED,
    BEGAN,
    FINISHED,
    FROM_THE_SMITH,
    LEFT,
    PROTOCOL,
    REFUSED,
    SEAT_JOINED,
    SEAT_SPOKE,
    STOPPED,
    BadFrame,
    Closed,
    Heard,
    Hello,
    Join,
    Leave,
    Present,
    Refused,
    Removed,
    SeatJoined,
    SeatLeft,
    Speak,
    SpeechBegan,
    SpeechEnded,
    Spoken,
    Stop,
    Time,
    read,
    write,
)
from smith_stage.venue import now

RATE = 15.0
"""How many characters of a speech are said in a second."""

STILL_HERE = 15.0
"""How often a stream that is being read says something when nothing happens, in seconds."""

LONGEST = 4000
"""How many characters one `heard` has at most."""

RULES = tuple(f"V-{n:02}" for n in range(1, 18))


def told_in(words: str) -> list[str]:
    """What was heard, in as many parts as a `heard` can hold. A word is cut only if it must be."""
    parts = []
    while len(words) > LONGEST:
        at = words.rfind(" ", 1, LONGEST + 1)
        at = LONGEST if at < 0 else at
        parts.append(words[:at])
        words = words[at:].removeprefix(" ")
    return [*parts, words]


@dataclass
class Seat:
    id: str
    name: str
    since: str
    key: str = field(default_factory=secrets.token_urlsafe, repr=False)
    inbox: asyncio.Queue[dict[str, Any]] = field(default_factory=asyncio.Queue)
    mouth: asyncio.Lock = field(default_factory=asyncio.Lock)
    """One person speaks from a seat at a time."""
    speaking: bool = False
    echoes: bool = False
    gone: bool = False


@dataclass
class Smith:
    """One stream of the smith's. What is sent to it is sent in the order it happened."""

    socket: WebSocket
    seat: str
    name: str = ""
    sending: asyncio.Queue[Any] = field(default_factory=asyncio.Queue)

    def tell(self, frame: Any) -> None:
        self.sending.put_nowait(frame)

    async def send_all(self) -> None:
        """Until there is no more to send: None is the end, and the stream is closed after it."""
        while (frame := await self.sending.get()) is not None:
            await self.socket.send_text(write(frame))
        await self.socket.close()


@dataclass
class Speech:
    asked: Speak
    by: Smith
    until: float
    stopped: asyncio.Future[str]
    began: float | None = None


class Room:
    """One meeting. Everything that changes it is one step, so what is told is in one order."""

    def __init__(self, meeting: str, rate: float, broken: str | None) -> None:
        self.meeting = meeting
        self.rate = rate
        self.broken = broken
        self.seats: dict[str, Seat] = {}
        self.smith: Smith | None = None
        self.open = True
        self.removed = False
        self.queue: deque[Speech] = deque()
        self.current: Speech | None = None
        self.given: set[str] = set()
        self.log: list[dict[str, Any]] = []
        self.changed = asyncio.Condition()
        self.speaker = asyncio.create_task(self._speak())
        self.last_heard: Heard | None = None

    # ── Seats ──────────────────────────────────────────────────────────────

    def join(self, name: str, inbox: asyncio.Queue[dict[str, Any]] | None = None) -> Seat:
        id = f"s-{name}" if self.broken == "V-01" else f"s-{uuid.uuid4()}"
        seat = Seat(id, name, now())
        seat.inbox = inbox or seat.inbox
        self.seats[seat.id] = seat
        self._tell(SeatJoined(seat.id, seat.name, Time(seat.since)))
        if self.broken != "V-09":
            self._stop_speaking(SEAT_JOINED)
        return seat

    def leave(self, seat: Seat) -> None:
        if seat.gone:
            return
        seat.gone = True
        self.seats.pop(seat.id, None)
        self._tell(SeatLeft(seat.id, Time(now())))
        self._happened()

    async def say(
        self, seat: Seat, words: str, lasts: float | None, part: float, unclear: bool, unnamed: bool
    ) -> str:
        """One stretch of speech from a seat. It is heard once it has ended."""
        utterance = f"h-{uuid.uuid4()}"
        async with seat.mouth:
            began, had = now(), self.smith
            seat.speaking = True
            self._tell(SpeechBegan(seat.id, Time(began)))
            if self.broken != "V-08":
                self._stop_speaking(SEAT_SPOKE)
            # As the venue knew it when the speech began: somebody else was speaking then or since.
            others = self._others_speaking(seat)
            try:
                await asyncio.sleep(len(words) / self.rate if lasts is None else lasts)
                others = others or self._others_speaking(seat)
            finally:
                seat.speaking = False
                self._happened()
            if seat.gone:
                return utterance
            heard = words.split()
            heard = words if part >= 1 else " ".join(heard[: max(1, int(len(heard) * part))])
            whose = None if unnamed else seat.id
            if others and self.broken == "V-04":
                whose = others[0].id
            ended = Time(now())
            told = [
                Heard(f"{utterance}-{n}" if n else utterance, whose, w, unclear, Time(began), ended)
                for n, w in enumerate([""] if unclear else told_in(heard))
            ]
            over = SpeechEnded(seat.id, Time(now()))
            # What began before the smith was here is not told to it.
            if self.smith and self.smith is had:
                for frame in [*told, over] if self.broken == "V-05" else [over, *told]:
                    self._tell(frame)
            elif self.smith:
                self._tell(over)
            self.last_heard = told[-1]
            for other in self.seats.values():
                if other is not seat:
                    other.inbox.put_nowait({"from": seat.name, "words": words})
        return utterance

    def _others_speaking(self, seat: Seat) -> list[Seat]:
        return [s for s in self.seats.values() if s.speaking and s is not seat]

    # ── The smith ──────────────────────────────────────────────────────────

    def admit(self, smith: Smith) -> None:
        """Gives the smith a seat, or says why there is none."""
        why = None
        if (self.removed and self.broken != "V-17") or not self.open:
            why = "not-admitted"
        elif self.smith and self.broken != "V-15":
            why = "held"
        if why:
            smith.tell(Refused(why))
            smith.tell(None)
            return
        self.smith = smith
        print(
            f"speech-venue: {smith.name} has a seat in {self.meeting}", file=sys.stderr, flush=True
        )
        here = [Present(s.id, s.name, Time(s.since)) for s in self.seats.values()]
        if self.broken == "V-02":
            here.append(Present(smith.seat, "the smith", Time(now())))
        speaking = tuple(s.id for s in self.seats.values() if s.speaking)
        smith.tell(Hello(self.meeting, smith.seat, tuple(here), speaking, "en"))
        if self.broken == "V-03" and self.last_heard:
            smith.tell(self.last_heard)

    def takes(self, smith: Smith, frame: Any) -> None:
        match frame:
            case Speak():
                self._asked_to_speak(smith, frame)
            case Stop(speech) if self.broken != "V-10":
                self._asked_to_stop(speech)
            case Leave():
                smith.tell(None)

    def left(self, smith: Smith) -> None:
        """Its stream ended: what it was saying stops, and what was waiting is dropped."""
        if self.broken != "V-14":
            for speech in [s for s in self.queue if s.by is smith]:
                self.queue.remove(speech)
                self._went(speech, STOPPED, 0, LEFT)
            if self.current and self.current.by is smith:
                self._stop_speaking(LEFT)
        if self.smith is smith:
            self.smith = None

    def remove_smith(self) -> None:
        self.removed = True
        self._end_stream(Removed("the venue removed the smith"))

    def close(self) -> None:
        self._end_stream(Closed())

    def restart(self) -> None:
        """As a venue that was restarted: every stream ends, and no seat is known to be the same."""
        self._end_stream(None)
        before = list(self.seats.values())
        self.seats.clear()
        for seat in before:
            seat.gone = True
            new = self.join(seat.name, seat.inbox)
            new.echoes = seat.echoes
            new.inbox.put_nowait({"seat": new.id, "key": new.key})

    def _end_stream(self, last: Any) -> None:
        if smith := self.smith:
            if last:
                smith.tell(last)
            smith.tell(None)
            self.left(smith)

    # ── Speaking ───────────────────────────────────────────────────────────

    def _asked_to_speak(self, smith: Smith, asked: Speak) -> None:
        loop = asyncio.get_running_loop()
        speech = Speech(asked, smith, loop.time() + asked.wait, loop.create_future())
        self._note(asked, "given", 0)
        if asked.speech in self.given and self.broken != "V-11":
            self._went(speech, REFUSED, 0, AGAIN)
        elif self.broken != "V-13" and not marks.are_of(asked.marked, asked.words):
            self._went(speech, REFUSED, 0, "marks")
        else:
            self.given.add(asked.speech)
            self.queue.append(speech)
            self._happened()

    def _asked_to_stop(self, id: str) -> None:
        if self.current and self.current.asked.speech == id:
            self._stop_speaking(ASKED)
        for speech in [s for s in self.queue if s.asked.speech == id]:
            self.queue.remove(speech)
            self._went(speech, STOPPED, 0, ASKED)

    def _stop_speaking(self, why: str) -> None:
        """Stops at once, and says so at once: what follows is told after it."""
        speech, self.current = self.current, None
        if speech:
            spent = asyncio.get_running_loop().time() - speech.began
            characters = min(int(spent * self.rate), len(speech.asked.words))
            self._went(speech, STOPPED, characters, why)
            speech.stopped.set_result(why)

    async def _speak(self) -> None:
        """One speech at a time, in the order they came, each when nobody is speaking."""
        loop = asyncio.get_running_loop()
        while True:
            async with self.changed:
                await self.changed.wait_for(lambda: self.queue)
                speech = self.queue[-1 if self.broken == "V-12" else 0]
                if self.broken != "V-07" and any(s.speaking for s in self.seats.values()):
                    with contextlib.suppress(TimeoutError):
                        async with asyncio.timeout_at(speech.until):
                            await self.changed.wait_for(partial(self._may_speak, speech))
                if speech not in self.queue:
                    continue
                self.queue.remove(speech)
                self.current, speech.began = speech, loop.time()
                self._went(speech, BEGAN, 0)
            await asyncio.wait([speech.stopped], timeout=len(speech.asked.words) / self.rate)
            if self.current is speech:
                self.current = None
                self._went(speech, FINISHED, len(speech.asked.words))

    def _may_speak(self, speech: Speech) -> bool:
        return speech not in self.queue or not any(s.speaking for s in self.seats.values())

    def _went(self, speech: Speech, state: str, characters: int, why: str | None = None) -> None:
        asked = speech.asked
        speech.by.tell(Spoken(asked.speech, state, characters, Time(now()), why))
        self._note(asked, state, characters, why)
        if state != REFUSED:
            heard = {"from": "the smith", "speech": asked.speech, "words": asked.words}
            told = {**heard, "marked": asked.marked, "state": state, "characters": characters}
            for seat in self.seats.values():
                seat.inbox.put_nowait(told)
        if state in (FINISHED, STOPPED) and characters:
            self._echo(asked.words[:characters])

    def _echo(self, words: str) -> None:
        """What the smith said, heard from a seat whose person has it on a loudspeaker."""
        seats = list(self.seats.values())
        for seat in seats[:1] if self.broken == "V-06" else [s for s in seats if s.echoes]:
            at = Time(now())
            self._tell(Heard(f"h-{uuid.uuid4()}", seat.id, words, False, at, at))

    def _note(self, asked: Speak, state: str, characters: int, why: str | None = None) -> None:
        self.log.append(
            {
                "number": len(self.log) + 1,
                "speech": asked.speech,
                "words": asked.words,
                "marked": asked.marked,
                "state": state,
                "characters": characters,
                **({"why": why} if why else {}),
                "at": now(),
            }
        )
        self._happened()

    def longer_than(self, count: int) -> bool:
        return len(self.log) > count

    # ── Telling ────────────────────────────────────────────────────────────

    def _tell(self, frame: Any) -> None:
        if self.smith:
            self.smith.tell(frame)

    def _happened(self) -> None:
        async def notify() -> None:
            async with self.changed:
                self.changed.notify_all()

        task = asyncio.get_running_loop().create_task(notify())
        _notifying.add(task)
        task.add_done_callback(_notifying.discard)


_notifying: set[asyncio.Task[None]] = set()
"""Held until they are done: the loop itself holds a task by nothing that keeps it."""


class SpeechVenue:
    """Every meeting of one stand-in venue."""

    def __init__(self, key: str, rate: float = RATE, broken: str | None = None) -> None:
        self.key = key
        self.rate = rate
        self.broken = broken
        self.rooms: dict[str, Room] = {}

    def room(self, meeting: str) -> Room:
        if meeting not in self.rooms:
            self.rooms[meeting] = Room(meeting, self.rate, self.broken)
        return self.rooms[meeting]

    def app(self) -> Starlette:
        at = "/meetings/{meeting}"

        @contextlib.asynccontextmanager
        async def lifespan(_: Starlette) -> AsyncIterator[None]:
            yield
            for room in self.rooms.values():
                room.close()
                room.speaker.cancel()

        return Starlette(
            routes=[
                WebSocketRoute(f"{at}/participant", self._participant),
                Route(f"{at}/sit", self._sit),
                Route(at + "/seats/{seat}/say", self._of_seat(self._say), methods=["POST"]),
                Route(at + "/seats/{seat}", self._of_seat(self._leaves), methods=["DELETE"]),
                Route(at + "/seats/{seat}/echo", self._of_seat(self._echoes), methods=["PUT"]),
                Route(f"{at}/door", self._door, methods=["PUT"]),
                Route(f"{at}/remove-smith", self._switch(Room.remove_smith), methods=["POST"]),
                Route(f"{at}/restart", self._switch(Room.restart), methods=["POST"]),
                Route(f"{at}/spoken", self._spoken),
            ],
            lifespan=lifespan,
        )

    # ── The interface ──────────────────────────────────────────────────────

    async def _participant(self, socket: WebSocket) -> None:
        sent = socket.headers.get("authorization", "")
        if not secrets.compare_digest(sent.encode(), f"Bearer {self.key}".encode()):
            await socket.close()
            return
        if PROTOCOL not in socket.scope["subprotocols"]:
            await socket.close()
            return
        await socket.accept(subprotocol=PROTOCOL)
        room = self.room(socket.path_params["meeting"])
        smith = Smith(socket, f"s-{uuid.uuid4()}")
        sending = asyncio.create_task(smith.send_all())
        reading = asyncio.create_task(self._read(room, smith))
        try:
            await asyncio.wait([sending, reading], return_when=asyncio.FIRST_COMPLETED)
        finally:
            room.left(smith)
            for task in (sending, reading):
                task.cancel()
            await asyncio.gather(sending, reading, return_exceptions=True)

    async def _read(self, room: Room, smith: Smith) -> None:
        joined = False
        with contextlib.suppress(WebSocketDisconnect):
            while True:
                message = await smith.socket.receive()
                if message["type"] == "websocket.disconnect":
                    return
                if message.get("text") is None:
                    if room.broken == "V-16":
                        continue
                    await smith.socket.close(1003)
                    return
                try:
                    frame = read(message["text"], FROM_THE_SMITH)
                    if joined == isinstance(frame, Join):
                        raise BadFrame("join is the first frame, and only the first")
                except BadFrame as e:
                    await smith.socket.close(1002, str(e)[:100])
                    return
                if joined:
                    room.takes(smith, frame)
                else:
                    joined, smith.name = True, frame.name
                    room.admit(smith)

    # ── Seats and switches ─────────────────────────────────────────────────

    async def _sit(self, request: Request) -> Response:
        """A seat, for as long as this stream is read."""
        room = self.room(request.path_params["meeting"])
        seat = room.join(request.query_params.get("name", "Somebody"))

        async def events() -> AsyncIterator[str]:
            try:
                yield event({"seat": seat.id, "key": seat.key})
                while True:
                    try:
                        yield event(await asyncio.wait_for(seat.inbox.get(), STILL_HERE))
                    except TimeoutError:
                        yield ": still here\n\n"
            finally:
                # Its seat now: a restart of the venue gives it another.
                for here in [s for s in room.seats.values() if s.inbox is seat.inbox]:
                    room.leave(here)

        return StreamingResponse(events(), media_type="text/event-stream")

    def _of_seat(self, does: Callable) -> Callable:
        """A route of one seat, for whoever has its key."""

        async def checked(request: Request) -> Response:
            room = self.room(request.path_params["meeting"])
            seat = room.seats.get(request.path_params["seat"])
            if not seat:
                return JSONResponse({"error": "this seat is not in the meeting"}, 404)
            sent = request.headers.get("authorization", "")
            if not secrets.compare_digest(sent.encode(), f"Bearer {seat.key}".encode()):
                return JSONResponse({"error": "only the seat itself does that"}, 403)
            return await does(request, room, seat)

        return checked

    async def _say(self, request: Request, room: Room, seat: Seat) -> Response:
        asked = request.query_params
        try:
            lasts = float(asked["for"]) if "for" in asked else None
            part = float(asked.get("part", 1))
        except ValueError:
            return JSONResponse({"error": "for and part are numbers"}, 400)
        if not 0 < part <= 1 or not 0 <= (lasts or 0) < 3600:
            return JSONResponse({"error": "for is some seconds, and part is of 1"}, 400)
        words = (await request.body()).decode()
        unclear, unnamed = asked.get("unclear") == "true", asked.get("unnamed") == "true"
        utterance = await room.say(seat, words, lasts, part, unclear, unnamed)
        return JSONResponse({"utterance": utterance}, 202)

    async def _leaves(self, _: Request, room: Room, seat: Seat) -> Response:
        room.leave(seat)
        return Response(status_code=204)

    async def _echoes(self, _: Request, __: Room, seat: Seat) -> Response:
        seat.echoes = True
        return Response(status_code=204)

    async def _door(self, request: Request) -> Response:
        self.room(request.path_params["meeting"]).open = bool((await request.json())["open"])
        return Response(status_code=204)

    def _switch(self, does: Callable[[Room], None]) -> Callable:
        async def switched(request: Request) -> Response:
            does(self.room(request.path_params["meeting"]))
            return Response(status_code=204)

        return switched

    async def _spoken(self, request: Request) -> Response:
        room = self.room(request.path_params["meeting"])
        after = int(request.query_params.get("after", 0))

        async def events() -> AsyncIterator[str]:
            sent = after
            # At once, so that whoever reads knows that nothing from here on is missed.
            yield ": reading\n\n"
            while True:
                for told in room.log[sent:]:
                    yield event(told)
                    sent += 1
                async with room.changed:
                    if len(room.log) > sent:
                        continue
                    try:
                        async with asyncio.timeout(STILL_HERE):
                            await room.changed.wait_for(partial(room.longer_than, sent))
                    except TimeoutError:
                        yield ": still here\n\n"

        return StreamingResponse(events(), media_type="text/event-stream")


def event(told: dict[str, Any]) -> str:
    return f"data: {json.dumps(told, ensure_ascii=False)}\n\n"
