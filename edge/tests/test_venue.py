import asyncio
import json

import pytest
from conftest import VENUE_KEY, until
from websockets.asyncio.server import serve

from smith_edge import venue as v

AT = "2026-01-01T09:00:00Z"


async def first(frames, kind):
    async with asyncio.timeout(5):
        async for frame in frames:
            if isinstance(frame, kind):
                return frame


async def test_the_smith_takes_a_seat_and_is_told_who_is_here(venue):
    async with venue.sitter("Carol") as carol:
        stream = await v.join(venue.address, VENUE_KEY, "The smith", "e-1")
        assert [(s.id, s.name) for s in stream.seats] == [(carol.seat, "Carol")]
        assert stream.seats[0].voucher.startswith(f"{carol.seat}@")
        said = asyncio.create_task(carol.say("hello there"))
        heard = await first(stream.frames(), v.Heard)
        assert (heard.seat, heard.words, heard.unclear) == (carol.seat, "hello there", False)
        assert heard.utterance == await said
        await stream.leave()
        await until(lambda: venue.venue.rooms["m"].smith is None)


async def test_what_the_smith_says_is_spoken_and_told(venue):
    stream = await v.join(venue.address, VENUE_KEY, "The smith", "e-1")
    stream.speak("m/1", "I am here", "<speak>I am here</speak>", 1)
    frames = stream.frames()
    states = [(await first(frames, v.Spoken)).state for _ in range(2)]
    assert states == ["began", "finished"]
    await stream.leave()


async def test_a_seat_that_is_not_given_says_why(venue):
    held = await v.join(venue.address, VENUE_KEY, "The smith", "e-1")
    with pytest.raises(v.NoSeat, match="already has a seat"):
        await v.join(venue.address, VENUE_KEY, "The smith", "e-2")
    await held.leave()
    await venue.http.put("/door", json={"open": False})
    with pytest.raises(v.NoSeat, match="nobody let the smith in"):
        await v.join(venue.address, VENUE_KEY, "The smith", "e-2")
    with pytest.raises(v.NoSeat, match="could not be reached"):
        await v.join(venue.address, "another key", "The smith", "e-2")
    with pytest.raises(v.NoSeat, match="could not be reached"):
        await v.join("ws://127.0.0.1:1/meetings/m", VENUE_KEY, "The smith", "e-2")


async def scripted(*sent, then=None):
    """What an edge makes of a venue that sends just this after its hello."""
    closed = asyncio.get_running_loop().create_future()

    async def venue(socket):
        await socket.recv()
        await socket.send(json.dumps({"type": "hello", "seat": "s-0", "seats": []}))
        for frame in sent:
            await socket.send(frame if isinstance(frame, bytes) else json.dumps(frame))
        await socket.wait_closed()
        closed.set_result(socket.close_code)

    async with serve(venue, "127.0.0.1", 0, subprotocols=[v.PROTOCOL]) as server:
        port = server.sockets[0].getsockname()[1]
        stream = await v.join(f"ws://127.0.0.1:{port}", VENUE_KEY, "The smith", "e-1")
        got = []
        try:
            async with asyncio.timeout(3):
                async for frame in stream.frames():
                    got.append(frame)
                    if len(got) == then:
                        break
        finally:
            await stream.leave()
        return got, await closed


async def test_sound_closes_the_stream_and_is_told_to_nobody():
    got, code = await scripted({"type": "seat.left", "seat": "s-1", "at": AT}, b"RIFF")
    assert (got, code) == ([v.Left("s-1")], 1003)


async def test_a_frame_of_a_later_version_is_passed_over():
    got, _ = await scripted({"type": "picture", "x": 1}, {"type": "closed"}, then=1)
    assert got == [v.Closed()]


async def test_a_frame_that_is_not_as_the_interface_says_is_not_guessed_at():
    with pytest.raises(v.Broken) as broken:
        await scripted({"type": "heard", "utterance": "h", "seat": "s", "words": ["secret"]})
    assert "secret" not in str(broken.value)


async def test_the_smiths_own_seat_is_never_one_of_the_others():
    hello = {"type": "hello", "seat": "s-0", "seats": []}
    others = [{"seat": s, "name": s, "since": AT} for s in ("s-0", "s-1")]
    assert [s.id for s in v.admitted(json.dumps({**hello, "seats": others}))] == ["s-1"]


def test_a_venue_that_goes_silent_is_gone_within_half_a_minute():
    assert v.PING_EVERY + v.PONG_WITHIN == 30
