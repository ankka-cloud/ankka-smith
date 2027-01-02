import asyncio
import contextlib
import os
import signal
import sys
from pathlib import Path

import pytest
from conftest import VENUE_KEY, until
from fake_smith import KEY

from smith_edge import cli
from smith_edge.passing import End, hold, not_taken
from smith_edge.service import Service, Wanted

EDGE = Path(sys.executable).parent / "smith-edge"


@contextlib.asynccontextmanager
async def holding(smith, service, venue, wait=5.0, edge="e-1"):
    """An edge that has the seat, in this process: what it comes to is awaited."""
    smith.meetings["m-1"] = venue.address
    stop = asyncio.Event()
    async with Service(service, KEY, edge) as calls:
        after = await calls.take("m-1")
        wanted = Wanted("m-1", venue.address, "The smith")
        task = asyncio.create_task(hold(calls, wanted, after, VENUE_KEY, wait, stop))
        task.stop = stop
        await until(lambda: smith.of("seats") or task.done())
        try:
            yield task
        finally:
            stop.set()
            await asyncio.wait_for(task, 5)


async def test_what_is_said_goes_to_the_service_and_what_the_smith_says_to_the_venue(
    smith, service, venue
):
    async with venue.sitter("Carol") as carol:
        first = smith.says("I am the smith.")
        async with holding(smith, service, venue):
            assert [s["seat"] for s in smith.of("seats")[0]["seats"]] == [carol.seat]
            await until(lambda: venue.went(first) == ["given", "began", "finished"])
            assert venue.spoken[0]["marked"] == "<speak>I am the smith.</speak>"
            utterance = await carol.say("Smith, what runs?")
            await until(lambda: smith.of("heard"))
            assert smith.of("heard")[0]["utterance"] == utterance
            await until(lambda: len(smith.of("spoken")) == 2)
            assert [(n, b["state"]) for n, b in smith.of("spoken")] == [
                (1, "began"),
                (1, "finished"),
            ]


async def test_what_is_for_one_seat_is_not_spoken(smith, service, venue):
    alone = smith.says("for carol", to={"seat": "s-1"})
    after = smith.says("for everybody")
    async with holding(smith, service, venue):
        await until(lambda: venue.went(after))
        assert venue.went(alone) == []


async def test_nothing_from_before_the_number_the_service_gave_is_spoken(smith, service, venue):
    before, smith.after, after = smith.says("before"), 1, smith.says("after")
    async with holding(smith, service, venue):
        await until(lambda: venue.went(after))
        assert venue.went(before) == []


@pytest.mark.parametrize("venue", ["V-08"], indirect=True)
async def test_the_smith_is_stopped_when_a_seat_speaks_even_by_a_venue_that_does_not(
    smith, service, venue
):
    """20 times, each within a second of the venue's `speech.began` (SC-006)."""
    took = []
    async with venue.sitter("Carol") as carol, holding(smith, service, venue):
        for _ in range(20):
            speech = smith.says("a long answer " * 60, "answer")
            await until(lambda s=speech: "began" in venue.went(s))
            began = asyncio.get_running_loop().time()
            saying = asyncio.create_task(carol.say("wait"))
            await until(lambda s=speech: "stopped" in venue.went(s))
            took.append(asyncio.get_running_loop().time() - began)
            await saying
    assert max(took) < 1, took
    print(f"SC-006: the longest of {len(took)} stops took {max(took):.3f} seconds")
    assert {s["why"] for s in venue.spoken if s["state"] == "stopped"} == {"asked"}


@pytest.mark.parametrize("venue", ["V-09"], indirect=True)
async def test_an_answer_is_stopped_for_a_newcomer_and_so_is_one_that_waits(smith, service, venue):
    speaking = smith.says("a long answer " * 60, "answer")
    waiting = smith.says("another answer", "answer")
    notice = smith.says("a notice")
    async with holding(smith, service, venue):
        await until(lambda: "began" in venue.went(speaking) and venue.went(notice))
        async with venue.sitter("Sam"):
            await until(lambda: "finished" in venue.went(notice))
            assert venue.went(speaking)[-1] == "stopped"
            assert venue.went(waiting) == ["given", "stopped"]


async def test_an_answer_on_its_way_when_somebody_joins_is_not_spoken(smith, service, venue):
    smith.slow_to_seat = 0.3
    async with holding(smith, service, venue):
        await asyncio.sleep(0.2)
        async with venue.sitter("Sam"):
            # Decided with who was here before, while the service does not know of Sam.
            late = smith.says("an answer", "answer")
            await until(lambda: smith.of("joined"))
            notice = smith.says("a seat joined")
            await until(lambda: "finished" in venue.went(notice))
            assert venue.went(late) == []


async def test_what_is_told_is_told_in_the_order_it_happened(smith, service, venue):
    async with venue.sitter("Carol") as carol, holding(smith, service, venue):
        smith.slow_to_seat = 0.2
        async with venue.sitter("Sam") as sam:
            await sam.say("hello")
            await carol.say("welcome")
        await until(lambda: smith.of("left"))
        kinds = [k for k, _ in smith.told if k in ("joined", "heard", "left")]
        assert kinds == ["joined", "heard", "heard", "left"]


@pytest.mark.parametrize(
    ("switch", "end", "why"),
    [("/remove-smith", End.REMOVED, "removed"), ("/restart", End.CUT, "stopping")],
)
async def test_the_seat_is_given_up_as_it_ended(smith, service, venue, switch, end, why):
    async with holding(smith, service, venue) as task:
        await venue.http.post(switch)
        assert await asyncio.wait_for(asyncio.shield(task), 5) is end
        assert smith.of("gave-up") == [why]


async def test_a_meeting_that_is_over_at_the_venue_has_nobody_in_it(smith, service, venue):
    async with venue.sitter("Carol"), holding(smith, service, venue) as task:
        venue.venue.rooms["m"].speaker.get_loop().call_soon_threadsafe(venue.venue.rooms["m"].close)
        assert await asyncio.wait_for(asyncio.shield(task), 5) is End.CLOSED
        assert smith.of("seats")[-1]["seats"] == []
        assert smith.of("gave-up") == ["ended"]


async def test_a_hold_that_is_anothers_leaves_the_venue(smith, service, venue):
    async with holding(smith, service, venue) as task:
        smith.holder = "e-2"
        assert await asyncio.wait_for(asyncio.shield(task), 5) is End.LOST
        await until(lambda: venue.venue.rooms["m"].smith is None)
        assert smith.of("gave-up") == []


async def test_a_venue_that_gives_no_seat_is_told_to_the_service(smith, service, venue):
    await venue.http.put("/door", json={"open": False})
    async with holding(smith, service, venue) as task:
        assert await asyncio.wait_for(asyncio.shield(task), 5) is End.REFUSED
        assert smith.of("refused") == ["nobody let the smith in"]


# ── The program ────────────────────────────────────────────────────────────


@contextlib.asynccontextmanager
async def program(service, venue, cwd, **more):
    env = {
        "PATH": os.environ["PATH"],
        "SMITH_URL": service,
        "SMITH_VENUE_KEY": KEY,
        "SMITH_SPEECH_VENUES": venue.address.removesuffix("/meetings/m"),
        "SMITH_SPEECH_VENUE_KEY": VENUE_KEY,
        **more,
    }
    running = await asyncio.create_subprocess_exec(
        EDGE, cwd=cwd, env=env, stderr=asyncio.subprocess.PIPE
    )
    try:
        yield running
    finally:
        with contextlib.suppress(ProcessLookupError):
            running.kill()
        await running.wait()


async def test_two_edges_and_one_seat(smith, service, venue, tmp_path):
    """The second joins no venue; it has the seat once the first is killed, and holds nothing."""
    async with (
        venue.sitter("Carol") as carol,
        program(service, venue, tmp_path) as one,
        program(service, venue, tmp_path) as two,
    ):
        smith.meetings["m-1"] = venue.address
        await until(lambda: smith.of("seats"), 15)
        await carol.say("words that are kept nowhere")
        await asyncio.sleep(1)
        assert len(smith.of("take")) == len(smith.of("seats")) == 1
        lines = {p: asyncio.create_task(p.stderr.readline()) for p in (one, two)}
        await until(lambda: any(t.done() for t in lines.values()))
        first = next(p for p, t in lines.items() if t.done())
        first.kill()
        await first.wait()
        smith.holder = None  # as its hold runs out
        await until(lambda: len(smith.of("seats")) == 2, 15)
        assert len(set(smith.of("take"))) == 2
        assert list(tmp_path.iterdir()) == []


async def test_an_edge_that_is_told_to_stop_gives_the_seat_up(smith, service, venue, tmp_path):
    smith.meetings["m-1"] = venue.address
    async with program(service, venue, tmp_path) as running:
        await until(lambda: smith.of("seats"), 15)
        running.send_signal(signal.SIGTERM)
        assert await asyncio.wait_for(running.wait(), 5) == 0
        assert smith.of("gave-up") == ["stopping"]
        await until(lambda: venue.venue.rooms["m"].smith is None)


async def test_a_refused_edge_tries_again(smith, service, venue, tmp_path):
    await venue.http.put("/door", json={"open": False})
    smith.meetings["m-1"] = venue.address
    async with program(service, venue, tmp_path):
        await until(lambda: smith.of("refused"), 15)
        await venue.http.put("/door", json={"open": True})
        await until(lambda: smith.of("seats"), 10)


async def test_an_edge_joins_no_venue_that_is_not_listed(smith, service, venue, tmp_path):
    smith.meetings["m-1"] = venue.address
    async with program(service, venue, tmp_path, SMITH_SPEECH_VENUES="ws://127.0.0.1:1"):
        await asyncio.sleep(2)
        assert smith.told == []


def test_the_settings_are_read_and_the_keys_are_not_shown():
    env = {
        "SMITH_URL": "http://smith",
        "SMITH_VENUE_KEY": "secret-1",
        "SMITH_SPEECH_VENUES": "wss://a.test, wss://b.test/",
        "SMITH_SPEECH_VENUE_KEY": "secret-2",
    }
    known = cli.settings(env)
    assert (known.venues, known.wait) == (("wss://a.test", "wss://b.test"), 5.0)
    assert known.lists("wss://b.test/m") and not known.lists("wss://a.test.other/m")
    assert "secret" not in repr(known)
    for name in env:
        with pytest.raises(cli.NotSet, match=name):
            cli.settings({k: v for k, v in env.items() if k != name})


async def test_an_utterance_the_service_does_not_take_is_named_and_the_edge_goes_on(
    smith, service, venue, capsys
):
    smith.takes_no_utterance = True
    async with venue.sitter("Carol") as carol, holding(smith, service, venue):
        await carol.say("Smith, what runs?")
        await until(lambda: smith.of("heard"))
        speech = smith.says("still here")
        await until(lambda: "finished" in venue.went(speech))
    assert "an utterance was not taken" in capsys.readouterr().err


def test_an_utterance_that_is_too_long_is_said_to_be():
    assert not_taken("a" * 4001) == ": 4001 characters, and 4000 is the most"
    assert not_taken("a" * 4000) == ""
