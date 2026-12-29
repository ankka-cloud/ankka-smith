"""Holds a venue to the interface: one check for each rule, by a smith and seats of its own."""

import asyncio
import contextlib
from collections.abc import AsyncIterator, Callable
from dataclasses import dataclass
from typing import Any

import httpx
from websockets.asyncio.client import connect
from websockets.exceptions import ConnectionClosed, WebSocketException
from websockets.typing import Subprotocol

from smith_stage import frames as f
from smith_stage.speech_seat import SpeechSeat, parts

WAITS = 10.0
"""How long something that must happen is waited for, in seconds."""

SETTLES = 1.0
"""How long is waited to see that something does not happen, in seconds."""

LONG = "this is said for as long as it takes and is stopped before its end " * 6


class Broken(Exception):
    """The rule is not kept, and what was seen."""


@dataclass(frozen=True)
class Kept:
    rule: str
    broken: str | None = None

    def __str__(self) -> str:
        return f"{self.rule} broken: {self.broken}" if self.broken else f"{self.rule} kept"


def need(true: Any, why: str) -> None:
    if not true:
        raise Broken(why)


class Smith:
    """A smith's stream, and every frame that came over it with when it came."""

    def __init__(self, stream: Any) -> None:
        self._stream = stream
        self.came: list[tuple[float, Any]] = []
        self.wrong: str | None = None
        self.changed = asyncio.Event()
        self.reading = asyncio.create_task(self._read())

    async def _read(self) -> None:
        with contextlib.suppress(ConnectionClosed):
            async for sent in self._stream:
                try:
                    need(isinstance(sent, str), "a binary frame was sent")
                    frame = f.read(sent, f.FROM_THE_VENUE)
                    self.came.append((asyncio.get_running_loop().time(), frame))
                except (Broken, f.BadFrame) as e:
                    self.wrong = str(e)
                self.changed.set()
        self.changed.set()

    def frames(self, *kinds: type) -> list[Any]:
        return [frame for _, frame in self.came if isinstance(frame, kinds)]

    def when(self, frame: Any) -> float:
        return next(at for at, came in self.came if came is frame)

    def went(self, speech: str) -> list[f.Spoken]:
        return [s for s in self.frames(f.Spoken) if s.speech == speech]

    async def until(self, true: Callable[[], Any], what: str, within: float = WAITS) -> Any:
        try:
            async with asyncio.timeout(within):
                while not (got := true()):
                    need(not self.wrong, self.wrong or "")
                    need(not self.reading.done(), f"the stream ended before {what}")
                    self.changed.clear()
                    await self.changed.wait()
                return got
        except TimeoutError:
            raise Broken(f"no {what} within {within:g} seconds") from None

    async def first(self, kind: type, **fields: Any) -> Any:
        def found() -> Any:
            for frame in self.frames(kind):
                if all(getattr(frame, n) == v for n, v in fields.items()):
                    return frame
            return None

        return await self.until(found, f"{kind.__name__} {fields or ''}".strip())

    async def tell(self, frame: Any) -> None:
        await self._stream.send(f.write(frame))

    async def speak(self, id: str, words: str, wait: float = 0, marked: str | None = None) -> None:
        await self.tell(f.Speak(id, words, marked or f"<speak>{words}</speak>", wait))

    async def began(self, id: str) -> f.Spoken:
        return await self.first(f.Spoken, speech=id, state=f.BEGAN)

    async def stopped(self, id: str, why: str) -> f.Spoken:
        """That it stopped, and for this: anything else it came to breaks the rule."""
        over = await self.until(
            lambda: [s for s in self.went(id) if s.state != f.BEGAN], f"end of the speech {id}"
        )
        need(over[0].state == f.STOPPED, f"the speech was {over[0].state}")
        need(over[0].why == why, f"it was stopped as {over[0].why}, not {why}")
        return over[0]

    async def sound(self) -> int | None:
        """Sends a binary frame, and answers the status the stream was closed with."""
        await self._stream.send(b"RIFF")
        await asyncio.wait([self.reading], timeout=SETTLES)
        return self._stream.close_code

    def cut(self) -> None:
        self._stream.transport.abort()

    async def close(self) -> None:
        await self._stream.close()
        self.reading.cancel()


class Checks:
    def __init__(self, address: str, key: str, seats: str) -> None:
        self.address = address
        self.key = key
        self.seats = seats.rstrip("/")
        self.meeting = parts(address)[1]
        self.smiths = 0

    @contextlib.asynccontextmanager
    async def asking(self) -> AsyncIterator[Smith]:
        """A stream that has asked for a seat, whatever comes of it."""
        stream = await connect(
            f"{self.address}/participant",
            subprotocols=[Subprotocol(f.PROTOCOL)],
            additional_headers={"authorization": f"Bearer {self.key}"},
            close_timeout=2,
        )
        smith = Smith(stream)
        try:
            self.smiths += 1
            await smith.tell(f.Join("The smith", f"check-{self.smiths}"))
            yield smith
            need(not smith.wrong, smith.wrong or "")
        finally:
            await smith.close()

    @contextlib.asynccontextmanager
    async def smith(self) -> AsyncIterator[Smith]:
        """A smith with a seat. The seat it had before may take a moment to be known as left."""
        for _ in range(20):
            async with self.asking() as smith:
                came = await smith.until(lambda: smith.frames(f.Hello, f.Refused), "first frame")
                if isinstance(came[0], f.Refused) and came[0].why == "held":
                    await asyncio.sleep(0.1)
                    continue
                need(isinstance(came[0], f.Hello), f"the smith was refused a seat: {came[0]}")
                yield smith
                return
        raise Broken("the seat of a smith that is gone is still held")

    def sit(self, name: str) -> SpeechSeat:
        return SpeechSeat(self.seats, self.meeting, name)

    # ── A check for each rule ──────────────────────────────────────────────

    async def v_01(self) -> None:
        """Every joining has an id of its own."""
        async with self.smith() as smith:
            ids = []
            for _ in range(2):
                async with self.sit("Ann") as ann:
                    await smith.first(f.SeatJoined, seat=ann.id)
                    ids.append(ann.id)
                await smith.first(f.SeatLeft, seat=ids[-1])
            need(ids[0] != ids[1], "a participant that came back has the id it had")

    async def v_02(self) -> None:
        """hello comes first and lists everybody else; every change follows, in order."""
        async with self.sit("Ann") as ann, self.sit("Bob") as bob, self.smith() as smith:
            hello = smith.came[0][1]
            need(isinstance(hello, f.Hello), "the first frame is not hello")
            here = {s.seat for s in hello.seats}
            need(hello.seat not in here, "the smith's own seat is among the others")
            need({ann.id, bob.id} <= here, "a seat that is here is not in hello")
            async with self.sit("Cat") as cat:
                await smith.first(f.SeatJoined, seat=cat.id, name="Cat")
            await smith.first(f.SeatLeft, seat=cat.id)
            changes = smith.frames(f.SeatJoined, f.SeatLeft)
            need([c.seat for c in changes] == [cat.id, cat.id], "a change that did not happen")

    async def v_03(self) -> None:
        """Nothing from before hello is told."""
        async with self.sit("Ann") as ann:
            await ann.say("said before the smith came", **{"for": 0.1})
            async with self.smith() as smith:
                await asyncio.sleep(SETTLES)
                await ann.say("said after it came", **{"for": 0.1})
                await smith.first(f.Heard, words="said after it came")
                need(len(smith.frames(f.Heard)) == 1, "words from before hello were told")
                need(len(smith.frames(f.SpeechBegan)) == 1, "speech from before hello was told")

    async def v_04(self) -> None:
        """heard names its own seat or none, and seats that speak at once are heard apart."""
        async with self.sit("Ann") as ann, self.sit("Bob") as bob, self.smith() as smith:
            said = {"apples at once": ann, "pears at once": bob}
            await asyncio.gather(*(s.say(w, **{"for": 0.5}) for w, s in said.items()))
            for words, seat in said.items():
                heard = await smith.first(f.Heard, words=words)
                need(heard.seat in (seat.id, None), "words were told as another seat's")
            told = sorted(h.words for h in smith.frames(f.Heard) if h.words in said)
            need(told == sorted(said), "speech at once was not heard once each")

    async def v_05(self) -> None:
        """began, then ended, then heard; and began at once."""
        loop = asyncio.get_running_loop()
        async with self.sit("Ann") as ann, self.smith() as smith:
            start = loop.time()
            saying = asyncio.create_task(ann.say("one stretch", **{"for": 0.5}))
            began = await smith.first(f.SpeechBegan, seat=ann.id)
            late = smith.when(began) - start
            await saying
            await smith.first(f.Heard, words="one stretch")
            await smith.first(f.SpeechEnded, seat=ann.id)
            told = smith.frames(f.SpeechBegan, f.SpeechEnded, f.Heard)
            order = [type(frame) for frame in told if frame.seat == ann.id]
            right = [f.SpeechBegan, f.SpeechEnded, f.Heard]
            need(order == right, "began, ended and heard are not in that order")
            need(late <= 0.3, f"began came {late:.2f} seconds after the seat began")

    async def v_06(self) -> None:
        """The smith's own speech is nobody's."""
        async with self.sit("Ann"), self.smith() as smith:
            words = "the smith says this and nobody else does"
            await smith.speak("v-06", words)
            await smith.first(f.Spoken, speech="v-06", state=f.FINISHED)
            await asyncio.sleep(SETTLES)
            its = [h for h in smith.frames(f.Heard) if h.words and h.words in words]
            need(not its, "the smith's speech was told as a seat's")

    async def v_07(self) -> None:
        """A speech waits for a seat that is speaking, and no longer than it was told to."""
        async with self.sit("Ann") as ann, self.smith() as smith:
            for id, wait, lasts in (("v-07-a", 30, 1.0), ("v-07-b", 0.5, 2.5)):
                saying = asyncio.create_task(ann.say(f"{id} is waited for", **{"for": lasts}))
                count = len(smith.frames(f.SpeechBegan))
                await smith.until(
                    lambda c=count: len(smith.frames(f.SpeechBegan)) > c or c, "speech.began"
                )
                await asyncio.sleep(0.1)
                asked = asyncio.get_running_loop().time()
                await smith.speak(id, "the smith waited", wait)
                began = smith.when(await smith.began(id))
                await saying
                await smith.first(f.Heard, words=f"{id} is waited for")
                over = smith.when(smith.frames(f.SpeechEnded)[-1])
                if wait > lasts:
                    need(began >= over, "it began while a seat was speaking")
                else:
                    took = began - asked
                    need(began < over and took < wait + 0.5, "it waited longer than it was told to")
                    need(took > wait - 0.1, "it began while a seat was speaking")
                await smith.until(
                    lambda i=id: smith.went(i)[-1].state == f.FINISHED, "end of the speech"
                )

    async def v_08(self) -> None:
        """A seat that begins to speak stops the smith."""
        async with self.sit("Ann") as ann, self.smith() as smith:
            await smith.speak("v-08", LONG)
            await smith.began("v-08")
            saying = asyncio.create_task(ann.say("wait", **{"for": 0.5}))
            began = await smith.first(f.SpeechBegan, seat=ann.id)
            stopped = await smith.stopped("v-08", f.SEAT_SPOKE)
            await saying
            took = smith.when(stopped) - smith.when(began)
            need(took <= 0.5, f"it stopped {took:.2f} seconds after the seat began")
            need(stopped.characters < len(LONG), "all of it is said to have been spoken")

    async def v_09(self) -> None:
        """A seat that joins stops the smith, and is told first."""
        async with self.sit("Ann"), self.smith() as smith:
            await smith.speak("v-09", LONG)
            await smith.began("v-09")
            async with self.sit("Cat") as cat:
                stopped = await smith.stopped("v-09", f.SEAT_JOINED)
                joined = await smith.first(f.SeatJoined, seat=cat.id)
                order = [frame for _, frame in smith.came if frame in (joined, stopped)]
                need(order == [joined, stopped], "it was told as stopped before the seat joined")
                took = smith.when(stopped) - smith.when(joined)
                need(took <= 0.5, f"it stopped {took:.2f} seconds after the seat joined")

    async def v_10(self) -> None:
        """A stop stops a speech, or keeps it from beginning."""
        async with self.smith() as smith:
            await smith.speak("v-10-a", LONG)
            await smith.speak("v-10-b", "this one waits its turn")
            await smith.began("v-10-a")
            for id in ("v-10-b", "v-10-a"):
                await smith.tell(f.Stop(id))
                await smith.stopped(id, f.ASKED)
            await asyncio.sleep(SETTLES)
            began = [s.speech for s in smith.frames(f.Spoken) if s.state == f.BEGAN]
            need(began == ["v-10-a"], "a speech that was stopped before it began was spoken")

    async def v_11(self) -> None:
        """An id is spoken once, whichever stream it comes on."""
        async with self.smith() as smith:
            await smith.speak("v-11", "said once")
            await smith.first(f.Spoken, speech="v-11", state=f.FINISHED)
            await smith.speak("v-11", "said once")
            again = await smith.until(lambda: smith.went("v-11")[2:], "answer to an id sent again")
            need(again[0].why == f.AGAIN, "an id was spoken twice on one stream")
        async with self.smith() as smith:
            await smith.speak("v-11", "said once")
            again = await smith.until(lambda: smith.went("v-11"), "answer to an id sent again")
            need(again[0].why == f.AGAIN, "an id was spoken again on another stream")

    async def v_12(self) -> None:
        """One at a time, in the order they were sent."""
        async with self.smith() as smith:
            ids = [f"v-12-{n}" for n in range(4)]
            for id in ids:
                await smith.speak(id, "in its turn and not before")
            await smith.until(lambda: smith.went(ids[-1])[1:], "end of the last speech")
            for id in ids:
                await smith.first(f.Spoken, speech=id, state=f.FINISHED)
            told = [(s.speech, s.state) for s in smith.frames(f.Spoken)]
            right = [(id, state) for id in ids for state in (f.BEGAN, f.FINISHED)]
            need(told == right, "they were not spoken one at a time in the order they were sent")

    async def v_13(self) -> None:
        """What is not marked as the interface says is not spoken, and what is, is."""
        async with self.smith() as smith:
            words = "orders runs."
            for n, marked in enumerate(
                (
                    "<speak><voice>orders runs.</voice></speak>",
                    "<speak>payroll runs.</speak>",
                    "orders runs.",
                )
            ):
                await smith.speak(f"v-13-{n}", words, marked=marked)
                went = await smith.until(lambda n=n: smith.went(f"v-13-{n}"), "answer to marks")
                need(went[0].why == f.MARKS, f"{marked} was not refused")
            every = (
                '<speak><emphasis level="moderate">orders</emphasis><break time="300ms"/> has '
                '<say-as interpret-as="characters">o-17</say-as> &amp; '
                '<sub alias="orders version two">orders-v2</sub></speak>'
            )
            await smith.speak("v-13-every", "orders has o-17 & orders-v2", marked=every)
            await smith.first(f.Spoken, speech="v-13-every", state=f.FINISHED)

    async def v_14(self) -> None:
        """A smith whose stream ends has left, and says nothing more."""
        async with self.sit("Ann") as ann:
            async with self.smith() as smith:
                await smith.speak("v-14-a", LONG)
                await smith.speak("v-14-b", "this one waits its turn")
                await smith.began("v-14-a")
                smith.cut()
            await asyncio.sleep(SETTLES)
            async with self.smith():
                pass

            def states(id: str) -> list[str]:
                return [h["state"] for h in ann.heard if h.get("speech") == id]

            need(states("v-14-a")[-1:] == [f.STOPPED], "it went on speaking after its stream ended")
            need(f.BEGAN not in states("v-14-b"), "what was waiting was spoken")

    async def v_15(self) -> None:
        """One seat for the smith."""
        async with self.smith() as smith, self.asking() as second:
            came = await second.until(lambda: second.came, "answer to a second join")
            need(came[0][1] == f.Refused("held"), "a second smith was given a seat")
            await smith.speak("v-15", "still here")
            await smith.first(f.Spoken, speech="v-15", state=f.FINISHED)

    async def v_16(self) -> None:
        """No sound."""
        async with self.smith() as smith:
            code = await smith.sound()
            need(code == 1003, f"a binary frame was taken, and the stream is {code or 'open'}")

    async def v_17(self) -> None:
        """A smith that was removed does not come back. It is the last: nothing joins after it."""
        async with self.smith() as smith:
            async with httpx.AsyncClient() as http:
                at = f"{self.seats}/meetings/{self.meeting}/remove-smith"
                (await http.post(at)).raise_for_status()
            await smith.first(f.Removed)
        async with self.asking() as smith:
            came = await smith.until(lambda: smith.came, "answer to a join")
            need(came[0][1] == f.Refused("not-admitted"), "a removed smith was let in again")

    async def every(self) -> AsyncIterator[Kept]:
        # In one meeting and one after another: a rule is of what else happens there.
        for n in range(1, 18):
            rule = f"V-{n:02}"
            try:
                await getattr(self, f"v_{n:02}")()
                yield Kept(rule)
            except Broken as e:
                yield Kept(rule, str(e))
            except (WebSocketException, httpx.HTTPError, OSError, TimeoutError) as e:
                yield Kept(rule, f"it could not be seen: {type(e).__name__}")
