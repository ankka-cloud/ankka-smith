"""Plays a scene: seats its participants, says each line on its cue, and holds it to account."""

import asyncio
import contextlib
import uuid
from collections.abc import Callable
from typing import Any

import httpx

from smith_stage.person import Acting, Refused
from smith_stage.report import Played, Reply, holds, judge, report, shape_of
from smith_stage.scene import CLAIM_CODE, Line, People, Scene, SceneRefused
from smith_stage.speech_seat import SpeechSeat
from smith_stage.speech_stage import STARTS_WITHIN, SpeechStage, SpeechWith
from smith_stage.venue import Seat, Venue, now

LOOK = 0.2
"""How often the surface is looked at, and a record that is not written yet, in seconds."""

SETTLES = 1.0
"""How long after a reply the surface is given to become what it will be, in seconds."""

QUIET = 2.0
"""How long the smith says nothing before the last line is taken to have had its reply."""

OF_A_REPLY = {"says", "names", "names-none-of", "given", "basis"}

ARRIVES_WITHIN = 60.0

NO_REPLY = {"reading", "rest-alone"}
"""What the smith says about a question while it is answered, and what became of an answer."""


class Player:
    def __init__(
        self, scene: Scene, people: People, quiet: float = QUIET, speech: SpeechWith | None = None
    ) -> None:
        if not speech and (only := scene.only_in_speech):
            raise SceneRefused(only)
        self.scene = scene
        self.people = people
        self.quiet = quiet
        self.lines = [Played(line) for line in scene.lines]
        self.seats: dict[str, Seat | SpeechSeat] = {}
        self.speech_with = speech
        self.speech: SpeechStage | None = None
        # How much the venue had been given to speak when each line was said.
        self.given: dict[str, int] = {}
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
            if self.speech_with:
                stage = SpeechStage(
                    self.speech_with, self.people, lambda: self._start(self._tell())
                )
                self.speech = await stack.enter_async_context(stage)
            at = self.speech.address if self.speech else None
            self.meeting = await convener.invite(self.scene.addressing, at)
            stack.push_async_callback(self._end, convener)
            venue = Venue(self.people.smith, self.people.venue_key, self.meeting)
            venue.listeners.append(self._told)
            self.venue = await stack.enter_async_context(venue)
            if self.speech:
                try:
                    async with asyncio.timeout(STARTS_WITHIN):
                        await self._has_an_edge(convener)
                except TimeoutError:
                    last = "; ".join(e.last for e in self.speech.edges if e.last)
                    why = f"no edge took the seat in {STARTS_WITHIN:g} seconds"
                    raise Refused(f"{why}: {last}" if last else why) from None
            await self._seat_everybody()
            if self.speech:
                await self._arrived()
            watching = asyncio.create_task(self._watch(convener))
            try:
                await self._lines()
            finally:
                for task in (watching, *self.fetching):
                    task.cancel()
                await asyncio.gather(watching, *self.fetching, return_exceptions=True)
        for index, played in enumerate(self.lines):
            if played.at:
                self._what_was_spoken(index)
                since = self.told[self.from_[played.line.id] :]
                spoken = self.speech.spoken[self.given[played.line.id] :] if self.speech else []
                to_meeting = [s["words"] for s in since if s["to"] == "meeting"]
                played.expectations = judge(played, to_meeting + [s["words"] for s in spoken])
        return report(self.scene, self.lines)

    async def _end(self, convener: Acting) -> None:
        with contextlib.suppress(Refused, httpx.HTTPError):
            await convener.end(self.meeting)

    async def _seat_everybody(self) -> None:
        here = [n for n in self.scene.participants if not self.scene.arrives_late(n)]
        for name in here:
            self.seats[name] = await self._join(name)
        for name in here:
            if name in self.acting:
                await self._claim(name, lambda code: code, None)

    async def _join(self, name: str) -> Seat | SpeechSeat:
        return await (self.speech or self.venue).join(name)

    async def _has_an_edge(self, convener: Acting) -> None:
        holds = False
        while not holds:
            await asyncio.sleep(LOOK)
            holds = (await convener.meeting(self.meeting)).get("edge", {}).get("holds")

    async def _arrived(self) -> None:
        """What the smith says as it arrives, and of each claim, is over before the first line, or
        it would be taken for what came of it."""
        claims = sum(p.plays is not None for p in self.scene.participants.values())
        claims -= sum(map(self.scene.arrives_late, self.scene.participants))

        def over() -> bool:
            told = [s for s in self.told if s["to"] == "meeting"]
            return sum(s["kind"] == "claimed" for s in told) >= claims and all(
                map(self._over, told)
            )

        with contextlib.suppress(TimeoutError):
            async with asyncio.timeout(ARRIVES_WITHIN):
                await self._until(over)

    async def _claim(self, name: str, words: Callable[[str], str], played: Played | None) -> None:
        """Claims a participant's seat as their person does: a claim, a leave, a code said."""
        person = self.acting[name]
        claim, code = await person.claim(self.meeting)
        await self._speak(self.seats[name], words(code), played)
        await person.proved(self.meeting, claim)

    async def _speak(self, seat: Seat | SpeechSeat, words: str, played: Played | None) -> None:
        """Says it from a seat. A venue of speech hears it, and gives it an id, when it is over."""
        if isinstance(seat, SpeechSeat):
            utterance = await seat.say(words, **(played.line.heard if played else {}))
            if played:
                self._is_heard(played, utterance)
        else:
            utterance = f"u-{uuid.uuid4()}"
            # Known before it is said, so that a reply that is quick finds its line.
            if played:
                self._is_heard(played, utterance)
            await self.venue.send(seat, utterance, words)

    def _is_heard(self, played: Played, utterance: str) -> None:
        played.utterance = utterance
        for said in [s for s in self.told if s.get("replyTo") == utterance]:
            self._replied(played, said)

    async def _lines(self) -> None:
        loop = asyncio.get_running_loop()
        until = loop.time() + self.scene.limit
        said_at = loop.time()
        for index, played in enumerate(self.lines):
            if played.line.cue.kind == "with":
                continue  # said with the line it is beside
            try:
                async with asyncio.timeout_at(until):
                    await self._cue(index, said_at)
                    # The next answer moves the surface: what this one did with it is seen first.
                    await self._until(lambda: not self.settling)
            except TimeoutError:
                limit = f"{self.scene.limit:g} seconds"
                played.missed_cue = f"it did not happen within the {limit} of the scene"
                break
            beside = self.lines[index + 1 :]
            count = next(
                (n for n, p in enumerate(beside) if p.line.cue.kind != "with"), len(beside)
            )
            await asyncio.gather(*(self._say(p) for p in (played, *beside[:count])))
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
            case "reply" | "spoken" if cue.of is None:
                told = self.from_[self.lines[index - 1].line.id]
                await self._until(
                    lambda: any(self._is_reply(s) and self._over(s) for s in self.told[told:])
                )
            case "reply-to" | "spoken":
                first = next(p for p in self.lines if p.line.id == cue.of)
                await self._until(lambda: any(map(self._over, self._replies_to(first))))
            case "speaking":
                first = next(p for p in self.lines if p.line.id == cue.of)
                await self._until(lambda: any(map(self._begun, self._replies_to(first))))
            case "surface":
                await self._until(lambda: bool(self.shown) and self.shown[-1]["shape"] == cue.of)

    async def _say(self, played: Played) -> None:
        line: Line = played.line
        name = line.speaker
        self.from_[line.id] = len(self.told)
        played.in_speech = self.speech is not None
        self.given[line.id] = len(self.speech.spoken) if self.speech else 0
        if line.stops_edge:
            await self._stop_edge(played)
            return
        played.at = now()
        if CLAIM_CODE in line.says:
            self.seats[name] = await self._join(name)
            await self._claim(name, lambda code: line.says.replace(CLAIM_CODE, code), played)
        else:
            await self._speak(self.seats[name], line.says, played)

    # ── In speech ──────────────────────────────────────────────────────────

    async def _claimed(self) -> set[str]:
        convener = self.acting[self.scene.convener.name]
        return {s["name"] for s in (await convener.meeting(self.meeting))["seats"] if s["claimed"]}

    async def _stop_edge(self, played: Played) -> None:
        """Kills it, and goes on: another takes the seat by itself, and who has to claim again
        is seen when it has."""
        before = await self._claimed()
        played.at = self.speech.stop_edge(self.meeting)
        self._start(self._after_edge(played, before))

    async def _after_edge(self, played: Played, before: set[str]) -> None:
        convener = self.acting[self.scene.convener.name]
        here = True
        while here:  # until the smith knows that it is gone
            await asyncio.sleep(LOOK)
            here = (await convener.meeting(self.meeting)).get("edge", {}).get("holds")
        await self._has_an_edge(convener)
        played.lost = sorted(before - await self._claimed())
        await self._tell()

    def _steps(self, said: dict[str, Any]) -> list[dict[str, Any]]:
        """What the venue did with something the smith said to the meeting."""
        return self.speech.of(said["speech"]) if self.speech else []

    def _over(self, said: dict[str, Any]) -> bool:
        """Whether a reply is finished. One an edge left with is said again, and is not."""
        if not self.speech or said["to"] != "meeting":
            return True
        last = self._steps(said)[-1:]
        return bool(last) and (
            last[0]["state"] in ("finished", "refused")
            or (last[0]["state"] == "stopped" and last[0]["why"] != "left")
        )

    def _begun(self, said: dict[str, Any]) -> bool:
        steps = self._steps(said)
        return not self.speech or bool(steps and steps[-1]["state"] == "began")

    def _what_was_spoken(self, index: int) -> None:
        """Of what the venue was given after a line: what replies to it, and until the next line
        what replies to nothing."""
        if not self.speech:
            return
        played = self.lines[index]
        after = self.speech.spoken[self.given[played.line.id] :]
        later = [p for p in self.lines[index + 1 :] if p.at and p.line.cue.kind != "with"]
        until = self.given[later[0].line.id] if later else len(self.speech.spoken)
        replies = {s["speech"]: s.get("replyTo") for s in self.told}
        for step in [s for s in after if s["state"] == "given"]:
            to = replies.get(step["speech"])
            if to == played.utterance if to else step["number"] <= until:
                played.spoke.append(step["words"])
        if played.line.stops_edge:
            played.spoke_again = next((s["at"] for s in after if s["state"] == "given"), None)
        for reply in played.replies:
            steps = self.speech.of(reply.speech) if reply.speech else []
            if steps:
                last = steps[-1]
                why = {"why": last["why"]} if "why" in last else {}
                reply.spoke = {"words": last["words"], "characters": last["characters"], **why}

    # ── What the smith does ────────────────────────────────────────────────

    def _told(self, said: dict[str, Any]) -> None:
        self.told.append(said)
        played = next(
            (p for p in self.lines if p.utterance and p.utterance == said.get("replyTo")), None
        )
        if played:
            self._replied(played, said)
        self._start(self._tell())

    def _is_reply(self, said: dict[str, Any]) -> bool:
        return bool(said.get("replyTo")) and said["kind"] not in NO_REPLY

    def _replied(self, played: Played, said: dict[str, Any]) -> None:
        if self._is_reply(said):
            surface = "surface" in played.line.expect and played.surface is None
            if surface and played.line.id not in self.settling:
                self.settling.add(played.line.id)
                self._start(self._settle(played))
            if said["kind"] == "answer":
                self._start(self._answer(played, said, alone=False))
            else:
                order = (said["number"], 0)
                speech = said.get("speech")
                reply = Reply(order, said["kind"], said["words"], said["at"], speech=speech)
                played.add(reply)
                if said["kind"] == "alone-notice":
                    self._start(self._answer(played, said, alone=True))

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
                        speech = None if alone else said.get("speech")
                        played.add(
                            Reply(order, "answer", answer["text"], said["at"], given, basis, speech)
                        )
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
        return [
            s
            for s in self.told
            if played.utterance and s.get("replyTo") == played.utterance and self._is_reply(s)
        ]

    def _all_replied(self) -> bool:
        return all(self._has_what_it_expects(p) for p in self.lines)

    def _has_what_it_expects(self, played: Played) -> bool:
        """Whether what a line waits for has come, whatever it turns out to be."""
        expect = played.line.expect
        if not played.at:
            return True
        if (expect.get("replies") or OF_A_REPLY & expect.keys()) and not played.replies:
            return False
        if "claims-again" in expect and played.lost is None:
            return False
        if "spoke" in expect and self.speech and not any(map(self._over, self._replies_to(played))):
            return False
        kinds = [r.kind for r in played.replies]
        # The notice comes first, and the answer is read after it.
        if "alone-notice" in kinds and not played.answer:
            return False
        return "surface" not in expect or played.surface is not None

    async def _until_quiet(self) -> None:
        loop = asyncio.get_running_loop()

        def happened() -> tuple[int, int, bool]:
            spoken = self.speech.spoken if self.speech else []
            speaking = bool(spoken) and spoken[-1]["state"] in ("given", "began")
            return len(self.told), len(spoken), speaking

        last, since = happened(), loop.time()
        while loop.time() - since < self.quiet or self.fetching or last[2]:
            await asyncio.sleep(0.05)
            if happened() != last:
                last, since = happened(), loop.time()


async def play(
    scene: Scene, people: People, quiet: float = QUIET, speech: SpeechWith | None = None
) -> dict[str, Any]:
    return await Player(scene, people, quiet, speech).play()
