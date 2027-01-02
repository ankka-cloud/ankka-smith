"""A scene file and a people file, checked before anything is played."""

import os
import re
from collections.abc import Callable
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import yaml

ADDRESSINGS = ("by name", "by name and follow-ups", "by judgement")
GIVEN = ("to-the-meeting", "to-the-asker-alone", "to-the-meeting-on-yes")
SHAPES = ("presence", "estate", "service", "answer")
LEAVES = ("control-plane", "local", "kit")
CLAIM_CODE = "{claim-code}"


class SceneRefused(Exception):
    """The file cannot be played, and why."""


@dataclass(frozen=True)
class Participant:
    name: str
    plays: str | None = None
    convenes: bool = False


@dataclass(frozen=True)
class Cue:
    """What a line waits for.

    `kind` is start, reply, reply-to, surface, after, spoken, speaking or with.
    """

    kind: str
    of: str | float | None = None

    def __str__(self) -> str:
        return self.kind if self.of is None else f"{self.kind}: {self.of}"


@dataclass(frozen=True)
class Line:
    id: str
    speaker: str
    cue: Cue
    says: str
    expect: dict[str, Any] = field(default_factory=dict)
    heard: dict[str, Any] = field(default_factory=dict)
    """How a speech venue hears it: in part, or not to be made out."""
    stops_edge: bool = False
    """Not said by anybody: the edge that has the seat is killed when its cue comes."""


@dataclass(frozen=True)
class Scene:
    name: str
    limit: float
    participants: dict[str, Participant]
    lines: tuple[Line, ...]
    addressing: str | None = None

    @property
    def convener(self) -> Participant:
        return next(p for p in self.participants.values() if p.convenes)

    @property
    def only_in_speech(self) -> str | None:
        """What a text venue cannot play of it."""
        for line in self.lines:
            for is_there, what in (
                (line.stops_edge, "edge"),
                (line.heard, "heard"),
                (line.cue.kind == "with", "with"),
            ):
                if is_there:
                    return f"line {line.id} has {what}, which is for a speech venue"
        return None

    def arrives_late(self, name: str) -> bool:
        """Whether the claim code is a line of theirs: they take their seat when it comes."""
        return any(CLAIM_CODE in line.says for line in self.lines if line.speaker == name)


@dataclass(frozen=True)
class Person:
    name: str
    token: str = field(repr=False)
    leave: str = "control-plane"


@dataclass(frozen=True)
class People:
    smith: str
    venue_key: str = field(repr=False)
    people: dict[str, Person] = field(default_factory=dict)
    control_plane: str | None = None
    kit: str | None = None


def need(true: Any, why: str) -> None:
    if not true:
        raise SceneRefused(why)


def keys(value: Any, where: str, required: set[str], optional: set[str]) -> dict[str, Any]:
    need(isinstance(value, dict), f"{where} must be a mapping")
    missing = sorted(required - value.keys())
    need(not missing, f"{where} needs {', '.join(missing)}")
    unknown = sorted(str(k) for k in value.keys() - required - optional)
    need(not unknown, f"{where} has {', '.join(unknown)}, which is not a key here")
    return value


def seconds(value: Any, where: str) -> float:
    if isinstance(value, str) and (match := re.fullmatch(r"(\d+(?:\.\d+)?)s?", value)):
        value = float(match[1])
    number = isinstance(value, int | float) and not isinstance(value, bool)
    need(number and value > 0, f"{where} must be a number of seconds, such as 120s")
    return float(value)


def parse(text: str) -> Scene:
    top = keys(load(text), "a scene", {"scene", "limit", "participants", "lines"}, {"addressing"})
    way = top.get("addressing")
    need(way is None or way in ADDRESSINGS, f"addressing must be one of {', '.join(ADDRESSINGS)}")
    need(isinstance(top["participants"], dict), "participants must be a mapping")
    participants = {str(n): participant(str(n), p) for n, p in top["participants"].items()}
    conveners = [p for p in participants.values() if p.convenes]
    need(len(conveners) == 1, f"a scene has exactly one convener, and this has {len(conveners)}")
    need(conveners[0].plays, "the convener must play a person: only a person invites the smith")
    played = [p.plays for p in participants.values() if p.plays]
    need(len(played) == len(set(played)), "two participants play the same person")
    need(isinstance(top["lines"], list) and top["lines"], "lines must be a list with a line in it")
    lines: list[Line] = []
    for number, value in enumerate(top["lines"], 1):
        lines.append(line(value, number, participants, lines))
    limit = seconds(top["limit"], "limit")
    return Scene(str(top["scene"]), limit, participants, tuple(lines), way)


def participant(name: str, value: Any) -> Participant:
    given = keys(
        {} if value is None else value, f"participant {name}", set(), {"plays", "convenes"}
    )
    convenes = given.get("convenes", False)
    need(isinstance(convenes, bool), f"participant {name}: convenes must be true or false")
    plays = given.get("plays")
    need(plays is None or isinstance(plays, str), f"participant {name}: plays must name a person")
    return Participant(name, plays, convenes)


def line(value: Any, number: int, participants: dict[str, Participant], before: list[Line]) -> Line:
    if isinstance(value, dict) and "edge" in value:
        return edge(value, number, before)
    given = keys(value, f"line {number}", {"id", "from", "cue", "says"}, {"expect", "heard"})
    id, speaker, says = str(given["id"]), str(given["from"]), given["says"]
    need(id not in [b.id for b in before], f"line {id} is there twice")
    need(speaker in participants, f"line {id} is from {speaker}, who is not a participant")
    need(isinstance(says, str) and says.strip(), f"line {id} says nothing")
    need(
        CLAIM_CODE not in says or participants[speaker].plays,
        f"line {id} says a claim code, and {speaker} plays no person",
    )
    first = not any(b.speaker == speaker and CLAIM_CODE in b.says for b in before)
    need(CLAIM_CODE not in says or first, f"line {id} says the claim code of {speaker} again")
    how = heard(given.get("heard"), id)
    wanted = expect(given.get("expect"), id)
    need("claims-again" not in wanted, f"line {id} expects claims-again, which an edge: stop does")
    return Line(id, speaker, cue(given["cue"], id, before), says, wanted, how)


def edge(value: Any, number: int, before: list[Line]) -> Line:
    given = keys(value, f"line {number}", {"id", "edge", "cue"}, {"expect"})
    id = str(given["id"])
    need(id not in [b.id for b in before], f"line {id} is there twice")
    need(given["edge"] == "stop", f"line {id} has an edge that does not stop")
    wanted = expect(given.get("expect"), id)
    need(wanted.keys() <= {"claims-again"}, f"line {id} stops the edge: it expects claims-again")
    when = cue(given["cue"], id, before)
    need(when.kind != "with", f"line {id} stops the edge, which is not said with a line")
    return Line(id, "", when, "", wanted, stops_edge=True)


def heard(value: Any, line: str) -> dict[str, Any]:
    if value is None:
        return {}
    given = keys(value, f"heard of line {line}", set(), {"part", "unclear"})
    need(len(given) == 1, f"line {line} is heard in part or is unclear, one of the two")
    if "unclear" in given:
        need(given["unclear"] is True, f"line {line} has unclear, which can only be true")
    else:
        part = given["part"]
        number = isinstance(part, int | float) and not isinstance(part, bool)
        need(number and 0 < part < 1, f"line {line} has a part that is not between 0 and 1")
    return given


def cue(value: Any, line: str, before: list[Line]) -> Cue:
    if value in ("start", "reply", "spoken"):
        need(value == "start" or before, f"line {line} waits for a reply, and nothing is said yet")
        return Cue(value)
    need(isinstance(value, dict) and len(value) == 1, f"line {line} has a cue that is not one")
    kind, of = next(iter(value.items()))
    match kind:
        case "reply-to":
            known = [b.id for b in before if not b.stops_edge]
            need(str(of) in known, f"line {line} waits for a reply to {of}, no line before it")
            return Cue(kind, str(of))
        case "spoken" | "speaking":
            known = [b.id for b in before if not b.stops_edge]
            need(str(of) in known, f"line {line} waits for a reply to {of}, no line before it")
            return Cue(kind, str(of))
        case "with":
            last = before[-1] if before else None
            beside = last and not last.stops_edge and str(of) in (last.id, last.cue.of)
            need(
                beside and (str(of) == last.id or last.cue.kind == "with"),
                f"line {line} is said with {of}, which is not the line before it",
            )
            return Cue(kind, str(of))
        case "surface":
            need(of in SHAPES, f"line {line} waits for the shape {of}, which no surface has")
            return Cue(kind, of)
        case "after":
            return Cue(kind, seconds(of, f"the cue of line {line}"))
    raise SceneRefused(f"line {line} has the cue {kind}, which is not one")


def strings(value: Any) -> bool:
    return isinstance(value, list) and all(isinstance(v, str) for v in value)


def surface(value: Any) -> bool:
    return (
        isinstance(value, dict)
        and value.get("shape") in SHAPES
        and value.keys() <= {"shape", "about"}
        and (value.get("about") is None or isinstance(value["about"], dict))
    )


EXPECTATIONS: dict[str, tuple[Callable[[Any], bool], str]] = {
    "replies": (lambda v: isinstance(v, bool), "true or false"),
    "says": (lambda v: isinstance(v, str), "text"),
    "names": (strings, "a list of words"),
    "names-none-of": (strings, "a list of words"),
    "given": (lambda v: v in GIVEN, f"one of {', '.join(GIVEN)}"),
    "basis": (strings, "a list of readings"),
    "surface": (surface, "a shape, and what it is about"),
    "meeting-names-none-of": (strings, "a list of words"),
    "spoke": (lambda v: isinstance(v, str), "text"),
    "spoke-nothing": (lambda v: v is True, "true"),
    "claims-again": (lambda v: v is False, "false"),
}


def expect(value: Any, line: str) -> dict[str, Any]:
    given = keys({} if value is None else value, f"expect of line {line}", set(), set(EXPECTATIONS))
    for name, wanted in given.items():
        right, kind = EXPECTATIONS[name]
        need(right(wanted), f"line {line} expects {name}, which must be {kind}")
    of_a_reply = given.keys() - {
        *("replies", "surface", "meeting-names-none-of", "spoke-nothing", "claims-again")
    }
    need(
        given.get("replies") is not False or not of_a_reply,
        f"line {line} expects no reply, and something of the reply",
    )
    need(
        "spoke-nothing" not in given or "spoke" not in given,
        f"line {line} expects nothing to be spoken, and something",
    )
    return given


def parse_people(text: str, env: dict[str, str] | None = None) -> People:
    top = keys(
        load(text), "a people file", {"smith", "venue-key", "people"}, {"control-plane", "kit"}
    )
    need(isinstance(top["people"], dict), "people must be a mapping")
    environment = os.environ if env is None else env

    def secret(value: Any, where: str) -> str:
        need(isinstance(value, str) and value, f"{where} must be text, or env:NAME")
        if not value.startswith("env:"):
            return value
        name = value.removeprefix("env:")
        need(environment.get(name), f"{where} is in {name}, which is not set")
        return environment[name]

    people = {}
    for name, value in top["people"].items():
        given = keys(value, f"person {name}", {"token", "leave"}, set())
        leave = given["leave"]
        need(leave in LEAVES, f"person {name}: leave must be one of {', '.join(LEAVES)}")
        need(leave == "local" or top.get(leave), f"person {name} answers by {leave}: say where")
        people[str(name)] = Person(str(name), secret(given["token"], f"token of {name}"), leave)
    return People(
        str(top["smith"]).rstrip("/"),
        secret(top["venue-key"], "venue-key"),
        people,
        top.get("control-plane"),
        top.get("kit"),
    )


def load(text: str) -> Any:
    try:
        return yaml.safe_load(text)
    except yaml.YAMLError as e:
        raise SceneRefused(f"it is not YAML: {e}") from e


def read(scene: Path, people: Path) -> tuple[Scene, People]:
    """Both files, and everybody the scene plays is somebody the people file has."""
    try:
        parsed, known = parse(scene.read_text()), parse_people(people.read_text())
    except OSError as e:
        raise SceneRefused(str(e)) from e
    for p in parsed.participants.values():
        need(
            p.plays is None or p.plays in known.people,
            f"{p.name} plays {p.plays}, who is not in the people file",
        )
    return parsed, known
