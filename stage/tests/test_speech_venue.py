"""What the stand-in does that the interface does not ask of a venue. Its rules are held to in
test_check_venue.py."""

import asyncio
import contextlib
import json

import httpx
from running import Serving

from smith_stage import frames as f
from smith_stage.check_venue import Checks
from smith_stage.speech_seat import SpeechSeat, parts
from smith_stage.speech_venue import SpeechVenue, told_in


@contextlib.asynccontextmanager
async def venue(rate=200.0):
    with Serving(SpeechVenue("a-key", rate).app()) as host:
        yield Checks(f"ws://{host}/meetings/m", "a-key", f"http://{host}")


def go(test):
    def run():
        asyncio.run(asyncio.wait_for(test(), 20))

    run.__name__ = test.__name__
    return run


@go
async def test_a_seat_is_heard_in_part_or_not_made_out_or_from_no_seat():
    async with venue() as here, here.sit("Ann") as ann, here.smith() as smith:
        await ann.say("one two three four", part=0.5)
        await ann.say("mumble", unclear=True)
        await ann.say("whose was it", unnamed=True)
        heard = await smith.until(lambda: smith.frames(f.Heard)[2:], "three utterances")
        assert heard
        told = [(h.seat, h.words, h.unclear) for h in smith.frames(f.Heard)]
        assert told == [
            (ann.id, "one two", False),
            (ann.id, "", True),
            (None, "whose was it", False),
        ]


@go
async def test_a_long_stretch_of_speech_is_told_in_parts():
    words = " ".join(["reconciliation"] * 700)
    async with venue(rate=100_000) as here, here.sit("Ann") as ann, here.smith() as smith:
        await ann.say(words)
        await smith.until(lambda: smith.frames(f.Heard)[2:], "three parts")
        told = smith.frames(f.Heard)
        assert " ".join(h.words for h in told) == words
        assert all(len(h.words) <= 4000 for h in told)
        assert len({h.utterance for h in told}) == len(told) == 3


def test_a_word_longer_than_a_part_is_cut():
    assert told_in("a" * 4001) == ["a" * 4000, "a"]


@go
async def test_a_seat_hears_the_others_and_the_smith():
    async with (
        venue() as here,
        here.sit("Ann") as ann,
        here.sit("Bob") as bob,
        here.smith() as smith,
    ):
        await ann.say("hello")
        await smith.speak("m/1", "I am the smith")
        await smith.first(f.Spoken, speech="m/1", state=f.FINISHED)
        await asyncio.sleep(0.1)
        assert bob.heard[0] == {"from": "Ann", "words": "hello"}
        assert [h["state"] for h in bob.heard[1:]] == ["began", "finished"]
        assert bob.heard[1]["marked"] == "<speak>I am the smith</speak>"
        assert [h for h in ann.heard if h["from"] == "Ann"] == []


@go
async def test_only_a_seat_speaks_from_itself():
    async with venue() as here, here.sit("Ann") as ann, httpx.AsyncClient() as http:
        at = f"{here.seats}/meetings/m/seats"
        wrong = {"authorization": "Bearer guessed"}
        assert (await http.post(f"{at}/{ann.id}/say", headers=wrong)).status_code == 403
        assert (await http.post(f"{at}/nobody/say", headers=wrong)).status_code == 404


@go
async def test_a_seat_that_echoes_is_heard_saying_what_the_smith_says():
    async with venue() as here, here.sit("Ann") as ann, here.smith() as smith:
        await ann.echo()
        await smith.speak("m/1", "I am the smith")
        heard = await smith.first(f.Heard)
        assert (heard.seat, heard.words) == (ann.id, "I am the smith")


@go
async def test_the_switches():
    async with venue() as here, here.sit("Ann") as ann, httpx.AsyncClient() as http:
        at = f"{here.seats}/meetings/m"
        await http.put(f"{at}/door", json={"open": False})
        async with here.asking() as smith:
            assert await smith.first(f.Refused) == f.Refused("not-admitted")
        await http.put(f"{at}/door", json={"open": True})
        async with here.smith() as smith:
            await http.post(f"{at}/restart")
            await asyncio.wait([smith.reading], timeout=5)
        await asyncio.sleep(0.3)
        assert len(set(ann.ids)) == 2
        async with here.smith() as smith:
            assert [s.seat for s in smith.frames(f.Hello)[0].seats] == [ann.id]
            await ann.say("still here")
            assert (await smith.first(f.Heard)).seat == ann.id


@go
async def test_what_it_was_given_to_speak_is_read_from_any_number():
    async with venue() as here, here.smith() as smith, httpx.AsyncClient() as http:
        await smith.speak("m/1", "one")
        await smith.first(f.Spoken, state=f.FINISHED)
        got = []
        at = f"{here.seats}/meetings/m/spoken"
        async with http.stream("GET", at, params={"after": 1}) as answer:
            async for line in answer.aiter_lines():
                if line.startswith("data:"):
                    got.append(json.loads(line[5:]))
                if len(got) == 2:
                    break
        assert [(g["number"], g["state"], g["characters"]) for g in got] == [
            (2, "began", 0),
            (3, "finished", 3),
        ]


@go
async def test_a_smith_without_the_venues_key_has_no_seat():
    async with venue() as here:
        here.key = "guessed"
        try:
            async with here.asking():
                raise AssertionError("it was let in")
        except Exception as e:
            assert "403" in str(e)


def test_an_address_says_where_the_seats_are():
    assert parts("ws://localhost:8089/meetings/m1") == ("http://localhost:8089", "m1")
    assert parts("wss://calls.test/x/meetings/m1") == ("https://calls.test/x", "m1")
    assert SpeechSeat("http://x", "m", "Ann").name == "Ann"
