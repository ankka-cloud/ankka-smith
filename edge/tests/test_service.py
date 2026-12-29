import asyncio

import pytest
from conftest import until
from fake_smith import KEY

from smith_edge import service as s
from smith_edge.venue import Heard, Seat, Spoken

AT = "2026-01-01T09:00:00Z"


@pytest.fixture
async def edge(service, smith):
    smith.meetings["m-1"] = "ws://venue/m"
    async with s.Service(service, KEY, "e-1") as calls:
        yield calls


async def test_a_wanted_meeting_is_taken_by_one_edge(edge, service, smith):
    smith.after = 7
    assert await edge.wanted() == [s.Wanted("m-1", "ws://venue/m", "The smith")]
    assert await edge.take("m-1") == 7
    async with s.Service(service, KEY, "e-2") as other:
        assert await other.take("m-1") is None
        assert await other.wanted(0) == []


async def test_the_hold_is_kept_until_it_is_anothers(edge, smith, monkeypatch):
    monkeypatch.setattr(s, "RENEWS_EVERY", 0.02)
    await edge.take("m-1")
    keeping = asyncio.create_task(edge.keep("m-1"))
    await until(lambda: smith.renewed >= 3)
    smith.holder = "e-2"
    with pytest.raises(s.HoldLost):
        await asyncio.wait_for(keeping, 2)


async def test_a_service_that_is_away_too_long_has_given_the_seat_away(edge, smith, monkeypatch):
    monkeypatch.setattr(s, "AGAIN", 0.02)
    monkeypatch.setattr(s, "GIVES_UP_AFTER", 0.3)
    smith.away = True
    with pytest.raises(s.HoldLost):
        await asyncio.wait_for(edge.keep("m-1"), 2)


async def test_what_the_venue_tells_is_passed_on_as_it_came(edge, smith):
    carol = Seat("s-1", "Carol", AT)
    assert await edge.seats("m-1", [carol], AT)
    assert await edge.joined("m-1", Seat("s 2?", "Dev", AT))
    await edge.left("m-1", "s 2?")
    await edge.heard("m-1", Heard("h-1", "s-1", "hello", False, AT, AT))
    await edge.heard("m-1", Heard("h-2", None, "", True, AT, AT))
    await edge.spoken("m-1", 3, Spoken("m-1/3", "stopped", 9, "seat-spoke", AT))
    seat = {"seat": "s-1", "name": "Carol", "voucher": f"s-1@{AT}"}
    assert smith.told == [
        ("seats", {"edge": "e-1", "at": AT, "seats": [seat]}),
        ("joined", {"seat": "s 2?", "name": "Dev", "voucher": f"s 2?@{AT}"}),
        ("left", "s 2?"),
        (
            "heard",
            {
                "utterance": "h-1",
                "seat": "s-1",
                "words": "hello",
                "unclear": False,
                "began": AT,
                "at": AT,
            },
        ),
        (
            "heard",
            {
                "utterance": "h-2",
                "seat": "unnamed",
                "words": "",
                "unclear": True,
                "began": AT,
                "at": AT,
            },
        ),
        (
            "spoken",
            (
                3,
                {
                    "edge": "e-1",
                    "state": "stopped",
                    "characters": 9,
                    "why": "seat-spoke",
                    "at": AT,
                },
            ),
        ),
    ]


async def test_what_is_told_while_the_service_is_away_is_told_when_it_is_back(edge, smith):
    smith.away = True
    telling = asyncio.create_task(edge.heard("m-1", Heard("h-1", "s-1", "hello", False, AT, AT)))
    await asyncio.sleep(0.2)
    assert not telling.done()
    smith.away = False
    assert await asyncio.wait_for(telling, 3)
    assert [h["utterance"] for h in smith.of("heard")] == ["h-1"]


async def test_the_smiths_sayings_are_read_on_from_the_last(edge, smith):
    smith.says("one")
    smith.says("two")
    smith.says("three")
    smith.drops_said = True
    got = []
    async with asyncio.timeout(5):
        async for said in edge.said("m-1", 1):
            got.append(said.words)
            if len(got) == 2:
                break
    assert got == ["two", "three"]
    assert smith.asked_after == [1, 2]
