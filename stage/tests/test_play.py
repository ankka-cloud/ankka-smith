import asyncio
import copy
import time

import pytest
import yaml
from fake_smith import KEY, FakeSmith, Running

from smith_stage.play import play
from smith_stage.scene import parse, parse_people
from smith_stage.venue import Seat, Venue

RUNNING = ("to-the-meeting", "orders and stock are running.", ["GET /services/shop"], 0.1)
LATE = ("to-the-meeting", "3 orders are late.", ["shop/orders GET /late"], 0.8)
PAYROLL = ("to-the-asker-alone", "runs is running.", ["GET /services/payroll"], 0.1)


@pytest.fixture
def smith():
    fake = FakeSmith()
    fake.answers = {"are running": RUNNING, "are late": LATE, "payroll": PAYROLL}
    fake.shapes = {
        RUNNING[1]: {"shape": "estate", "anchor": {"kind": "project", "id": "shop"}},
        LATE[1]: {"shape": "service", "anchor": {"kind": "service", "id": "shop/orders"}},
    }
    return fake


def scene(*lines, limit=10, participants=None):
    here = {"carol": {"plays": "carol", "convenes": True}, "dev": {"plays": "dev"}}
    top = {"scene": "a scene", "limit": limit, "participants": participants or here}
    given = [
        {"id": f"l{n}", "from": who, "cue": cue, "says": says, "expect": expect}
        for n, (who, cue, says, expect) in enumerate(lines, 1)
    ]
    return parse(yaml.safe_dump({**top, "lines": given}))


def played(smith, what):
    with Running(smith) as address:
        file = {
            "smith": address,
            "venue-key": KEY,
            "kit": address,
            "people": {n: {"token": f"token-of-{n}", "leave": "kit"} for n in ("carol", "dev")},
        }
        return asyncio.run(play(what, parse_people(yaml.safe_dump(file)), quiet=0.4))


def order(smith):
    return [words for _, words, _ in smith.heard if not words.startswith("alpha")]


def when(smith, words):
    return next(at for _, said, at in smith.heard if words in said)


ASKS = "Smith, which services of shop are running?"
ASKS_LATE = "Smith, how many orders are late?"


def test_a_scene_is_played_from_its_first_line_to_its_last(smith):
    report = played(
        smith,
        scene(
            (
                "carol",
                "start",
                ASKS,
                {
                    "replies": True,
                    "given": "to-the-meeting",
                    "names": ["orders", "stock"],
                    "basis": ["GET /services/shop"],
                    "surface": {"shape": "estate", "about": {"project": "shop"}},
                },
            ),
            ("dev", "reply", "thank you", {"replies": False}),
            (
                "carol",
                {"after": 0.1},
                "Smith, what about payroll?",
                {
                    "given": "to-the-asker-alone",
                    "says": "runs is",
                    "meeting-names-none-of": ["payroll", "runs"],
                    "surface": {"shape": "estate"},
                },
            ),
        ),
    )
    assert report["result"] == "passed", report
    assert "failure" not in report
    assert order(smith) == [ASKS, "thank you", "Smith, what about payroll?"]
    first, second, third = report["lines"]
    assert first["replies"] == [
        {
            "kind": "answer",
            "words": RUNNING[1],
            "given": "to-the-meeting",
            "basis": ["GET /services/shop"],
            "at": "now",
        }
    ]
    assert second["replies"] == []
    assert [r["kind"] for r in third["replies"]] == ["alone-notice", "answer"]
    assert all(e["met"] for line in report["lines"] for e in line["expectations"])
    assert smith.ended


def test_each_participant_claims_their_seat_with_their_own_token_and_leave(smith):
    played(smith, scene(("carol", "start", "hello", {})))
    assert [(c["who"], c["given_by"], c["state"]) for c in smith.claims.values()] == [
        ("carol", "carol", "proved"),
        ("dev", "dev", "proved"),
    ]
    # Each code is said from the seat of the one who plays that person, before the first line.
    assert [(who, words) for who, words, _ in smith.heard] == [
        ("carol", "alpha beta c-1"),
        ("dev", "alpha beta c-2"),
        ("carol", "hello"),
    ]


def test_a_participant_that_plays_nobody_claims_nothing(smith):
    smith.answers = {"running": ("how-to-claim", "Claim this seat.", [], 0)}
    here = {"carol": {"plays": "carol", "convenes": True}, "sam": {}}
    report = played(
        smith,
        scene(("sam", "start", "Smith, is it running?", {"says": "claim"}), participants=here),
    )
    assert report["result"] == "passed"
    assert [c["who"] for c in smith.claims.values()] == ["carol"]
    assert report["lines"][0]["replies"][0]["kind"] == "how-to-claim"


def test_a_line_waits_for_the_reply_to_the_line_it_names(smith):
    report = played(
        smith,
        scene(
            ("carol", "start", ASKS_LATE, {"names": ["3"]}),
            ("carol", {"after": 0.05}, ASKS, {"names": ["orders"]}),
            ("dev", {"reply-to": "l1"}, "so many", {}),
        ),
    )
    assert report["result"] == "passed", report
    # The second is answered first, and that is not the reply the third line waits for.
    assert [s["words"] for s in smith.said[1:]] == [RUNNING[1], LATE[1]]
    assert when(smith, "so many") - when(smith, "are late") >= 0.8
    assert [line["replies"][0]["words"] for line in report["lines"][:2]] == [LATE[1], RUNNING[1]]


def test_a_line_waits_for_the_shape_of_the_surface(smith):
    played(
        smith,
        scene(
            ("carol", "start", ASKS_LATE, {}),
            ("dev", {"surface": "service"}, "there it is", {}),
        ),
    )
    assert when(smith, "there it is") - when(smith, "are late") >= 0.8


def test_a_line_waits_its_seconds_after_the_line_before_it(smith):
    played(smith, scene(("carol", "start", "one", {}), ("dev", {"after": 0.5}, "two", {})))
    assert 0.5 <= when(smith, "two") - when(smith, "one") < 1.5


@pytest.mark.parametrize(
    ("expect", "failure"),
    [
        ({"names": ["payroll"]}, ("names: payroll", "names: nothing")),
        ({"given": "to-the-asker-alone"}, ("given: to-the-asker-alone", "given: to-the-meeting")),
        ({"basis": []}, ("basis: nothing", "basis: GET /services/shop")),
        ({"replies": False}, ("replies: false", "replies: true")),
        ({"names-none-of": ["Stock"]}, ("names-none-of: Stock", "names-none-of: Stock")),
        ({"meeting-names-none-of": ["orders"]}, ("meeting-names-none-of: orders",) * 2),
        (
            {"surface": {"shape": "presence"}},
            (
                "surface: {'shape': 'presence'}",
                "surface: {'shape': 'estate', 'about': {'project': 'shop'}}",
            ),
        ),
    ],
)
def test_an_expectation_that_is_not_met_fails_the_scene_and_is_named(smith, expect, failure):
    report = played(smith, scene(("carol", "start", ASKS, expect)))
    assert report["result"] == "failed"
    assert report["failure"] == {"line": "l1", "expected": failure[0], "happened": failure[1]}


def test_nothing_said_is_not_a_reply_that_names_nothing(smith):
    report = played(
        smith, scene(("carol", "start", "nobody answers this", {"names-none-of": ["x"]}), limit=1)
    )
    assert report["failure"]["happened"] == "names-none-of: nothing"


def test_a_cue_that_never_happens_fails_the_scene_within_its_limit(smith):
    began = time.monotonic()
    report = played(
        smith,
        scene(
            ("carol", "start", "hello", {}),
            ("dev", {"surface": "service"}, "never said", {}),
            limit=1,
        ),
    )
    assert time.monotonic() - began < 5
    assert report["result"] == "failed"
    assert report["failure"] == {
        "line": "l2",
        "expected": "cue: surface: service",
        "happened": "it did not happen within the 1 seconds of the scene",
    }
    assert report["lines"][1]["at"] is None
    assert "never said" not in order(smith)


def test_a_claim_code_said_as_a_line_is_not_in_the_report(smith):
    report = played(
        smith,
        scene(("carol", "start", "hello", {}), ("dev", {"after": 0.1}, "I am {claim-code}", {})),
    )
    assert order(smith) == ["hello", "I am alpha beta c-2"]
    assert "alpha" not in str(report)


def test_two_playings_differ_only_in_their_times():
    def one():
        fake = FakeSmith()
        fake.answers = {"are running": RUNNING, "are late": LATE, "payroll": PAYROLL}
        lines = scene(
            ("carol", "start", ASKS_LATE, {"names": ["3"]}),
            ("carol", {"after": 0.05}, ASKS, {}),
            ("dev", {"reply-to": "l1"}, "Smith, and payroll?", {"given": "to-the-asker-alone"}),
        )
        return played(fake, lines)

    first, second = one(), one()
    times = [line["at"] for line in first["lines"]], [line["at"] for line in second["lines"]]
    assert times[0] != times[1]

    def without(report):
        held = copy.deepcopy(report)
        for line in held["lines"]:
            for told in (line, *line["replies"]):
                del told["at"]
        return held

    assert without(first) == without(second)


def test_a_seat_is_given_what_is_said_from_when_it_joined_and_its_own(smith):
    async def meeting(address):
        async with Venue(address, KEY, "m-1") as venue:
            carol = await venue.join("Carol")
            smith.tell("arrival", "I am the smith.")
            await venue.say(carol, "good morning")
            await asyncio.sleep(0.3)
            late = await venue.join("Late")
            smith.tell("how-to-claim", "to Carol", {"seat": carol.id})
            smith.tell("arrived", "to everybody")
            await venue.say(late, "hello")
            await asyncio.sleep(0.3)
            return [
                [seat.inbox.get_nowait().words for _ in range(seat.inbox.qsize())]
                for seat in (carol, late)
            ]

    with Running(smith) as address:
        carol, late = asyncio.run(meeting(address))
    assert sorted(carol) == sorted(["I am the smith.", "to Carol", "to everybody", "hello"])
    assert late == ["to everybody"]


def test_what_the_smith_says_is_reopened_from_where_it_ended(smith):
    async def meeting(address):
        async with Venue(address, KEY, "m-1") as venue:
            carol = await venue.join("Carol")
            for words in ("one", "two", "three"):
                smith.tell("answer", words)
            async with asyncio.timeout(5):
                return [(await carol.inbox.get()).words for _ in range(3)]

    smith.drops_after = 2
    with Running(smith) as address:
        assert asyncio.run(meeting(address)) == ["one", "two", "three"]
    assert smith.asked_after == [0, 2]


def test_an_event_that_cannot_be_read_is_passed_over(monkeypatch):
    """The one after it still arrives, on the same stream."""
    from contextlib import asynccontextmanager

    opened = []

    class Stream:
        def raise_for_status(self):
            pass

        async def aiter_lines(self):
            yield "data: {not json"
            yield 'data: {"number": 1}'
            yield 'data: {"number": 2, "to": "meeting", "words": "Good."}'
            await asyncio.sleep(60)

    @asynccontextmanager
    async def stream(*_, **__):
        opened.append(1)
        yield Stream()

    async def played():
        here = Venue("http://unused", "key", "m-1")
        monkeypatch.setattr(here._http, "stream", stream)
        seat = here.seats["s-1"] = Seat("s-1", "Carol")
        following = asyncio.create_task(here._follow())
        heard = await asyncio.wait_for(seat.inbox.get(), 5)
        following.cancel()
        return heard

    heard = asyncio.run(played())
    assert (heard.words, opened) == ("Good.", [1])
