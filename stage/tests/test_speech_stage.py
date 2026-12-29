"""The stage in speech, apart from a smith: `service` plays whole scenes in it."""

import asyncio
import shlex
import socket
import sys

import pytest
import yaml
from fake_smith import KEY, FakeSmith, Running

from smith_stage.person import Refused
from smith_stage.play import Player, play
from smith_stage.report import Played, Reply, judge
from smith_stage.scene import SceneRefused, parse, parse_people
from smith_stage.speech_stage import SpeechStage, SpeechWith

PEOPLE = {
    "smith": "http://127.0.0.1:1",
    "venue-key": KEY,
    "people": {"carol": {"token": "t", "leave": "kit"}},
    "kit": "http://127.0.0.1:1",
}


def scene(*lines):
    here = {"carol": {"plays": "carol", "convenes": True}}
    return parse(
        yaml.safe_dump({"scene": "s", "limit": 5, "participants": here, "lines": [*lines]})
    )


def says(id="l1", **more):
    return {"id": id, "from": "carol", "cue": "start", "says": "good morning", **more}


STOP = {"id": "e1", "edge": "stop", "cue": {"spoken": "l1"}}


def people(**more):
    return parse_people(yaml.safe_dump({**PEOPLE, **more}))


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def an_edge(does):
    return f"{shlex.quote(sys.executable)} -c {shlex.quote(does)}"


HAS_IT = """
import sys, time
print("smith-edge: has the seat in m-1", file=sys.stderr, flush=True)
time.sleep(60)
"""


def with_stage(command, does, edges=2):
    async def run():
        how = SpeechWith(f"ws://127.0.0.1:{free_port()}", "k", edges, command, 2000)
        async with SpeechStage(how, people(), lambda: None) as stage:
            await asyncio.wait_for(does(stage), 10)
        return stage

    return asyncio.run(run())


async def until(true):
    while not true():  # noqa: ASYNC110
        await asyncio.sleep(0.02)


def test_an_edge_that_is_killed_is_replaced_and_every_one_is_gone_at_the_end():
    killed = []

    async def does(stage):
        await until(lambda: len(stage.edges) == 2 and all(e.has == "m-1" for e in stage.edges))
        killed.append(stage.edges[0])
        assert stage.stop_edge("m-1")
        await until(lambda: killed[0] not in stage.edges and len(stage.edges) == 2)

    stage = with_stage(an_edge(HAS_IT), does)
    assert killed[0].process.returncode == -9
    assert all(e.process.returncode is not None for e in stage.edges)


def test_no_edge_with_the_seat_is_said():
    async def does(stage):
        await until(lambda: len(stage.edges) == 1)
        with pytest.raises(Refused, match="no edge of the stage has the seat"):
            stage.stop_edge("another")

    with_stage(an_edge(HAS_IT), does, edges=1)


def test_a_venue_that_cannot_be_held_is_said():
    async def run(host):
        async with SpeechStage(SpeechWith(host), people(), lambda: None):
            pass

    with pytest.raises(Refused, match="on this machine"):
        asyncio.run(run("wss://calls.example.test"))
    with socket.socket() as taken:
        taken.bind(("127.0.0.1", 0))
        taken.listen()
        with pytest.raises(Refused, match="could not be held"):
            asyncio.run(run(f"ws://127.0.0.1:{taken.getsockname()[1]}"))


@pytest.mark.parametrize("line", [says(heard={"unclear": True}), STOP])
def test_what_only_a_speech_venue_plays_is_refused_before_anything_is_played(line):
    smith = FakeSmith()
    with Running(smith) as address:
        lines = [line] if "says" in line else [says(), line]
        with pytest.raises(SceneRefused, match="which is for a speech venue"):
            asyncio.run(play(scene(*lines), people(smith=address, kit=address)))
    assert not smith.heard


# What was spoken, held against what the venue was given and nothing else.


def step(number, speech, state, words, **more):
    return {
        "number": number,
        "speech": speech,
        "state": state,
        "words": words,
        "characters": len(words),
        "at": f"t{number}",
        **more,
    }


class Heard:
    """The part of a speech stage that says what the venue was given."""

    def __init__(self, *spoken):
        self.spoken = list(spoken)
        self.of = lambda speech: [s for s in self.spoken if s["speech"] == speech]


def a_player(lines, spoken, told):
    player = Player(scene(*lines), people(), speech=SpeechWith())
    player.speech, player.told = Heard(*spoken), told
    for n, played in enumerate(player.lines):
        played.at, played.in_speech, played.utterance = f"t{n}", True, f"u-{n + 1}"
        player.given[played.line.id] = 0
    return player


def said(speech, reply_to=None, kind="answer", to="meeting"):
    return {"speech": speech, "replyTo": reply_to, "kind": kind, "to": to}


def test_a_reply_belongs_to_its_line_however_late_it_is_spoken():
    spoken = [
        step(1, "m/1", "given", "good morning to you"),
        step(2, "m/2", "given", "nobody asked"),
        step(3, "m/3", "given", "orders is running"),
    ]
    told = [said("m/1", "u-2"), said("m/2"), said("m/3", "u-1")]
    lines = [says(), says("l2", cue={"after": 1})]
    player = a_player(lines, spoken, told)
    player.given["l2"] = 2
    for n in range(2):
        player._what_was_spoken(n)
    # The second was given before the second line was said, so it is of the first.
    assert player.lines[0].spoke == ["nobody asked", "orders is running"]
    assert player.lines[1].spoke == []


def test_a_reply_an_edge_left_with_is_not_over():
    player = a_player([says()], [], [])
    reply = said("m/1", "u-1")
    assert not player._over(reply)
    player.speech.spoken.append(step(1, "m/1", "stopped", "ord", why="left"))
    assert not player._over(reply)
    player.speech.spoken.append(step(2, "m/1", "stopped", "ord", why="seat-spoke"))
    assert player._over(reply)
    assert player._over(said("m/9", "u-1", to={"seat": "s-1"}))


def of(expect, played):
    (result,) = judge(played, [])
    assert result["expect"] == next(iter(expect))
    return result["met"]


@pytest.mark.parametrize(
    ("expect", "spoke", "met"),
    [
        ({"spoke": "Payroll"}, ["payroll is running"], True),
        ({"spoke": "payroll"}, [], False),
        ({"spoke-nothing": True}, [], True),
        ({"spoke-nothing": True}, ["anything"], False),
    ],
)
def test_what_was_said_is_not_what_was_spoken(expect, spoke, met):
    played = Played(scene(says(expect=expect)).lines[0], in_speech=True, spoke=spoke)
    # The smith said it, which is not that anybody heard it.
    played.add(Reply((1, 0), "answer", "payroll is running", "t"))
    assert of(expect, played) == met


@pytest.mark.parametrize(("lost", "met"), [([], True), (["dev"], False), (None, False)])
def test_nobody_claims_again_only_when_another_edge_has_the_seat(lost, met):
    expect = {"claims-again": False}
    line = scene(says(), {**STOP, "expect": expect}).lines[1]
    assert of(expect, Played(line, lost=lost)) == met


def test_the_edges_are_started_as_the_environment_says():
    env = {"SMITH_SPEECH_VENUES": " ws://127.0.0.1:9/ , ws://b", "SMITH_SPEECH_VENUE_KEY": "k"}
    how = SpeechWith.of(env, edges=3)
    assert (how.host, how.key, how.edges) == ("ws://127.0.0.1:9", "k", 3)
    assert SpeechWith.of({}) == SpeechWith()
