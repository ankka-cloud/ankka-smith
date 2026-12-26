"""Plays a scene: seats its participants, says each line on its cue, and holds it to account."""

import asyncio
import contextlib
import uuid
from collections.abc import Callable
from typing import Any

import httpx

from smith_stage.person import Acting, Refused
from smith_stage.report import Played, Reply, holds, judge, report, shape_of
from smith_stage.scene import CLAIM_CODE, Line, People, Scene
from smith_stage.venue import Seat, Venue, now

LOOK = 0.2
"""How often the surface is looked at, and a record that is not written yet, in seconds."""

SETTLES = 1.0
"""How long after a reply the surface is given to become what it will be, in seconds."""

QUIET = 2.0
"""How long the smith says nothing before the last line is taken to have had its reply."""

OF_A_REPLY = {"says", "names", "names-none-of", "given", "basis"}


class Player:
    def __init__(self, scene: Scene, people: People, quiet: float = QUIET) -> None:
        self.scene = scene
        self.people = people
        self.quiet = quiet
        self.lines = [Played(line) for line in scene.lines]
        self.seats: dict[str, Seat] = {}
        self.acting: dict[str, Acting] = {}
        self.meeting = ""
        self.venue: Venue | None = None
        self.told: list[dict[str, Any]] = []
        self.shown: list[dict[str, Any]] = []
        # How much the smith had said when each line was said.
        self.from_: dict[str, int] = {}
        self.fetching: set[asyncio.Task[None]] = set()
        self.settling: set[str] = set()
        self.changed = asyncio.Condition()

    # ── The whole of it ────────────────────────────────────────────────────

    async def play(self) -> dict[str, Any]:
        async with contextlib.AsyncExitStack() as stack:
            for p in self.scene.participants.values():
                if p.plays:
                    acting = Acting(self.people.people[p.plays], self.people)
                    self.acting[p.name] = await stack.enter_async_context(acting)
            convener = self.acting[self.scene.convener.name]
            self.meeting = await convener.invite(self.scene.addressing)
            stack.push_async_callback(self._end, convener)
            venue = Venue(self.people.smith, self.people.venue_key, self.meeting)
            venue.listeners.append(self._told)
            self.venue = await stack.enter_async_context(venue)
            await self._seat_everybody()
            watching = asyncio.create_task(self._watch(convener))
            try:
                await self._lines()
            finally:
                for task in (watching, *self.fetching):
                    task.cancel()
                await asyncio.gather(watching, *self.fetching, return_exceptions=True)
        for played in self.lines:
            if played.at:
                since = self.told[self.from_[played.line.id] :]
                played.expectations = judge(
                    played, [s["words"] for s in since if s["to"] == "meeting"]
                )
        return report(self.scene, self.lines)

    async def _end(self, convener: Acting) -> None:
        with contextlib.suppress(Refused, httpx.HTTPError):
            await convener.end(self.meeting)

    async def _seat_everybody(self) -> None:
        here = [n for n in self.scene.participants if not self.scene.arrives_late(n)]
        for name in here:
            self.seats[name] = await self.venue.join(name)
        for name in here:
            if name in self.acting:
                await self._claim(name, lambda code: code)

    async def _claim(
        self, name: str, words: Callable[[str], str], utterance: str | None = None
    ) -> None:
        """Claims a participant's seat as their person does: a claim, a leave, a code said."""
        person = self.acting[name]
        claim, code = await person.claim(self.meeting)
        said = utterance or f"u-{uuid.uuid4()}"
        await self.venue.send(self.seats[name], said, words(code))
        await person.proved(self.meeting, claim)

    async def _lines(self) -> None:
        loop = asyncio.get_running_loop()
        until = loop.time() + self.scene.limit
        said_at = loop.time()
        for index, played in enumerate(self.lines):
            try:
                async with asyncio.timeout_at(until):
                    await self._cue(index, said_at)
                    # The next answer moves the surface: what this one did with it is seen first.
                    await self._until(lambda: not self.settling)
            except TimeoutError:
                limit = f"{self.scene.limit:g} seconds"
                played.missed_cue = f"it did not happen within the {limit} of the scene"
                break
            await self._say(played)
            said_at = loop.time()
        with contextlib.suppress(TimeoutError):
            async with asyncio.timeout_at(until):
                await self._until(self._all_replied)
                await self._until_quiet()

    # ── A line ─────────────────────────────────────────────────────────────

    async def _cue(self, index: int, before: float) -> None:
        cue = self.lines[index].line.cue
        match cue.kind:
            case "after":
                await asyncio.sleep(before + float(cue.of) - asyncio.get_running_loop().time())
            case "reply":
                told = self.from_[self.lines[index - 1].line.id]
                await self._until(lambda: any(s.get("replyTo") for s in self.told[told:]))
            case "reply-to":
                first = next(p for p in self.lines if p.line.id == cue.of)
                await self._until(lambda: bool(self._replies_to(first)))
            case "surface":
                await self._until(lambda: bool(self.shown) and self.shown[-1]["shape"] == cue.of)

    async def _say(self, played: Played) -> None:
        line: Line = played.line
        name = line.speaker
        # Known before it is said, so that a reply that is quick finds its line.
        played.utterance = f"u-{uuid.uuid4()}"
        self.from_[line.id] = len(self.told)
        played.at = now()
        if CLAIM_CODE in line.says:
            self.seats[name] = await self.venue.join(name)
            await self._claim(
                name, lambda code: line.says.replace(CLAIM_CODE, code), played.utterance
            )
        else:
            await self.venue.send(self.seats[name], played.utterance, line.says)

    # ── What the smith does ────────────────────────────────────────────────

    def _told(self, said: dict[str, Any]) -> None:
        self.told.append(said)
        played = next(
            (p for p in self.lines if p.utterance and p.utterance == said.get("replyTo")), None
        )
        if played:
            surface = "surface" in played.line.expect and played.surface is None
            if surface and played.line.id not in self.settling:
                self.settling.add(played.line.id)
                self._start(self._settle(played))
            if said["kind"] == "answer":
                self._start(self._answer(played, said, alone=False))
            else:
                order = (said["number"], 0)
                played.add(Reply(order, said["kind"], said["words"], said["at"]))
                if said["kind"] == "alone-notice":
                    self._start(self._answer(played, said, alone=True))
        self._start(self._tell())

    def _start(self, work: Any) -> None:
        task = asyncio.get_running_loop().create_task(work)
        self.fetching.add(task)
        task.add_done_callback(self.fetching.discard)

    async def _answer(self, played: Played, said: dict[str, Any], alone: bool) -> None:
        """The answer and its basis, read by its asker with their own token."""
        person = self.acting[played.line.speaker]
        while True:
            with contextlib.suppress(Refused, httpx.HTTPError):
                for answer in await person.answers(self.meeting):
                    to_asker = answer["given"] == "to-the-asker-alone"
                    if answer["question"] == played.utterance and (alone or not to_asker):
                        basis = [r["what"] for r in answer["basis"]]
                        order = (said["number"], 1)
                        given = "to-the-asker-alone" if alone else answer["given"]
                        played.add(Reply(order, "answer", answer["text"], said["at"], given, basis))
                        await self._tell()
                        return
            await asyncio.sleep(LOOK)

    async def _settle(self, played: Played) -> None:
        """What the surface became for a line: as wanted and still so, or what it was instead."""
        with contextlib.suppress(TimeoutError):
            async with asyncio.timeout(3 * SETTLES):
                wanted = played.line.expect["surface"]
                await self._until(lambda: bool(self.shown) and holds(wanted, self.shown[-1]))
        await asyncio.sleep(SETTLES)
        played.surface = self.shown[-1] if self.shown else {}
        self.settling.discard(played.line.id)
        await self._tell()

    async def _watch(self, convener: Acting) -> None:
        """The meeting's surface, as somebody in the meeting sees it."""
        while True:
            with contextlib.suppress(Refused, httpx.HTTPError):
                surface = shape_of(await convener.surface(self.meeting))
                if not self.shown or self.shown[-1] != surface:
                    self.shown.append(surface)
                    await self._tell()
            await asyncio.sleep(LOOK)

    # ── Waiting ────────────────────────────────────────────────────────────

    async def _tell(self) -> None:
        async with self.changed:
            self.changed.notify_all()

    async def _until(self, true: Callable[[], bool]) -> None:
        async with self.changed:
            await self.changed.wait_for(true)

    def _replies_to(self, played: Played) -> list[dict[str, Any]]:
        return [s for s in self.told if s.get("replyTo") == played.utterance]

    def _all_replied(self) -> bool:
        return all(self._has_what_it_expects(p) for p in self.lines)

    def _has_what_it_expects(self, played: Played) -> bool:
        """Whether what a line waits for has come, whatever it turns out to be."""
        expect = played.line.expect
        if not played.at:
            return True
        if (expect.get("replies") or OF_A_REPLY & expect.keys()) and not played.replies:
            return False
        kinds = [r.kind for r in played.replies]
        # The notice comes first, and the answer is read after it.
        if "alone-notice" in kinds and not played.answer:
            return False
        return "surface" not in expect or played.surface is not None

    async def _until_quiet(self) -> None:
        loop = asyncio.get_running_loop()
        heard, since = len(self.told), loop.time()
        while loop.time() - since < self.quiet or self.fetching:
            await asyncio.sleep(0.05)
            if len(self.told) != heard:
                heard, since = len(self.told), loop.time()


async def play(scene: Scene, people: People, quiet: float = QUIET) -> dict[str, Any]:
    return await Player(scene, people, quiet).play()
