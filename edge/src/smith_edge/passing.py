"""One meeting: what the venue tells goes to the service, and what the smith says to the venue."""

import asyncio
import contextlib
import sys
from collections.abc import Awaitable, Callable
from datetime import UTC, datetime
from enum import Enum

from smith_edge.service import HoldLost, Said, Service, Wanted
from smith_edge.venue import (
    Began,
    Broken,
    Closed,
    Frame,
    Heard,
    Joined,
    Left,
    NoSeat,
    Removed,
    Seat,
    Spoken,
    Venue,
    join,
)

ANSWER = "answer"

LONGEST = 4000
"""The most characters the service takes as one utterance."""


def not_taken(words: str) -> str:
    """Why the service took no utterance of these words, where the words say it."""
    size = len(words)
    return f": {size} characters, and {LONGEST} is the most" if size > LONGEST else ""


class End(Enum):
    """Why this edge has the seat no longer."""

    REFUSED = "the venue gave no seat"
    LOST = "the hold is another's, or the meeting ended"
    REMOVED = "the venue removed the smith"
    CLOSED = "the meeting is over at the venue"
    CUT = "the stream to the venue ended"
    STOPPED = "the edge was told to stop"


class Passing:
    """What is on its way, and nothing else: which speeches the venue has yet to finish."""

    def __init__(self, service: Service, meeting: str, venue: Venue, after: int, wait: float):
        self._service = service
        self._meeting = meeting
        self._venue = venue
        self._after = after
        self._wait = wait
        self._unfinished: dict[str, tuple[int, str]] = {}
        self._speaking: str | None = None
        self._arriving = 0
        self._following: asyncio.Task[None] | None = None
        self._failed: asyncio.Future[None] = asyncio.get_running_loop().create_future()
        # One queue, so that the service is told everything in the order it happened.
        self._telling: asyncio.Queue[Callable[[], Awaitable[None]]] = asyncio.Queue()

    async def run(self) -> End:
        telling = asyncio.create_task(self._tell_all())
        reading = asyncio.create_task(self._read())
        try:
            self._follow()
            await asyncio.wait(
                [telling, reading, self._failed], return_when=asyncio.FIRST_COMPLETED
            )
            for broken in (telling, self._failed):
                if broken.done():
                    broken.result()
            end = reading.result()
            # What was told before the end is passed on before the seat is given up.
            await self._telling.join()
            return end
        finally:
            self._failed.cancel()
            tasks = [t for t in (telling, reading, self._following) if t]
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)

    # ── From the venue ─────────────────────────────────────────────────────

    async def _read(self) -> End:
        try:
            async for frame in self._venue.frames():
                match frame:
                    case Removed():
                        return End.REMOVED
                    case Closed():
                        return End.CLOSED
                self._told(frame)
        except Broken as e:
            print(f"smith-edge: {e}", file=sys.stderr, flush=True)
        return End.CUT

    def _told(self, frame: Frame) -> None:
        """Whatever must be stopped is stopped before anything else is done."""
        match frame:
            case Began():
                if self._speaking:
                    self._venue.stop(self._speaking)
            case Joined(seat):
                self._stop_for_a_newcomer()
                self._telling.put_nowait(lambda: self._arrived(seat))
            case Left(seat):
                self._telling.put_nowait(lambda: self._service.left(self._meeting, seat))
            case Heard():
                self._telling.put_nowait(lambda: self._heard(frame))
            case Spoken():
                self._went(frame)

    def _stop_for_a_newcomer(self) -> None:
        """An answer was given to who was here. What the smith says from now on is read again
        once the service knows who came, and what it had sent and is not here yet is dropped."""
        self._arriving += 1
        if self._following:
            self._following.cancel()
            self._following = None
        # Those that wait first: one of them would begin as soon as the one before it stopped.
        for speech, (_, kind) in self._unfinished.items():
            if kind == ANSWER and speech != self._speaking:
                self._venue.stop(speech)
        if self._speaking:
            self._venue.stop(self._speaking)

    async def _arrived(self, seat: Seat) -> None:
        if not await self._service.joined(self._meeting, seat):
            # The service does not know who is here, so nothing more is said: the hold is lost.
            return
        self._arriving -= 1
        if not self._arriving:
            self._follow()

    async def _heard(self, heard: Heard) -> None:
        if not await self._service.heard(self._meeting, heard):
            why = not_taken(heard.words)
            print(f"smith-edge: an utterance was not taken{why}", file=sys.stderr, flush=True)

    def _went(self, spoken: Spoken) -> None:
        known = self._unfinished.get(spoken.speech)
        if not known:
            return
        if spoken.state == "began":
            self._speaking = spoken.speech
        else:
            del self._unfinished[spoken.speech]
            if self._speaking == spoken.speech:
                self._speaking = None
        number = known[0]
        self._telling.put_nowait(lambda: self._service.spoken(self._meeting, number, spoken))

    async def _tell_all(self) -> None:
        while True:
            tell = await self._telling.get()
            await tell()
            self._telling.task_done()

    # ── From the service ───────────────────────────────────────────────────

    def _follow(self) -> None:
        self._following = asyncio.create_task(self._say_all())

    async def _say_all(self) -> None:
        try:
            async for said in self._service.said(self._meeting, self._after):
                self._say(said)
        except Exception as e:
            # An edge that says nothing more must not go on having the seat.
            if not self._failed.done():
                self._failed.set_exception(e)

    def _say(self, said: Said) -> None:
        self._after = said.number
        # To one seat only: this venue has no way to say that, so it is not said here.
        if said.to_meeting:
            self._unfinished[said.speech] = (said.number, said.kind)
            self._venue.speak(said.speech, said.words, said.marked, self._wait)


async def hold(
    service: Service, wanted: Wanted, after: int, key: str, wait: float, stop: asyncio.Event
) -> End:
    """Has the seat the service gave until something ends it, and gives it up as it ended."""
    keeping = asyncio.create_task(service.keep(wanted.meeting))
    passing = asyncio.create_task(_sit(service, wanted, after, key, wait))
    stopping = asyncio.create_task(stop.wait())
    tasks = (keeping, passing, stopping)
    try:
        await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
        if passing.done():
            return passing.result()
        if stopping.done():
            await _cancelled(passing)
            await _within(service.give_up(wanted.meeting, "stopping"))
            return End.STOPPED
        try:
            keeping.result()
        except HoldLost as e:
            print(f"smith-edge: {e}", file=sys.stderr, flush=True)
        return End.LOST
    finally:
        for task in tasks:
            await _cancelled(task)


async def _sit(service: Service, wanted: Wanted, after: int, key: str, wait: float) -> End:
    try:
        venue = await join(wanted.address, key, wanted.name, service.edge)
    except NoSeat as e:
        await service.refused(wanted.meeting, str(e))
        return End.REFUSED
    try:
        if not await service.seats(wanted.meeting, venue.seats, now()):
            return End.LOST
        print(f"smith-edge: has the seat in {wanted.meeting}", file=sys.stderr, flush=True)
        end = await Passing(service, wanted.meeting, venue, after, wait).run()
        match end:
            case End.REMOVED:
                await service.give_up(wanted.meeting, "removed")
            case End.CLOSED:
                # Nobody is in a meeting that is over.
                await service.seats(wanted.meeting, [], now())
                await service.give_up(wanted.meeting, "ended")
            case End.CUT:
                await service.give_up(wanted.meeting, "stopping")
        return end
    finally:
        await venue.leave()


async def _cancelled(task: asyncio.Task) -> None:
    task.cancel()
    with contextlib.suppress(asyncio.CancelledError, Exception):
        await task


async def _within(work: Awaitable[None], seconds: float = 3) -> None:
    """A service that is away is not waited for: its hold runs out by itself."""
    with contextlib.suppress(TimeoutError):
        async with asyncio.timeout(seconds):
            await work


def now() -> str:
    return datetime.now(UTC).isoformat()
