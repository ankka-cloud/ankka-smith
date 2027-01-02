"""What the smith did with each line, held against what the scene expects."""

from dataclasses import dataclass, field
from typing import Any

from smith_stage.scene import Line, Scene


@dataclass
class Reply:
    """One thing the smith said about a line. An answer has how it was given, and its basis."""

    order: tuple[int, int]
    kind: str
    words: str
    at: str
    given: str | None = None
    basis: list[str] | None = None
    speech: str | None = None
    spoke: dict[str, Any] | None = None
    """What of it a speech venue was given to speak, how much it spoke and why it stopped."""

    def json(self) -> dict[str, Any]:
        told = {"kind": self.kind, "words": self.words}
        answer = {} if self.given is None else {"given": self.given, "basis": self.basis}
        spoke = {"spoke": self.spoke} if self.spoke else {}
        return {**told, **answer, **spoke, "at": self.at}


@dataclass
class Played:
    """A line, and what came of it. `at` is empty until it is said."""

    line: Line
    utterance: str | None = None
    at: str | None = None
    replies: list[Reply] = field(default_factory=list)
    expectations: list[dict[str, Any]] = field(default_factory=list)
    missed_cue: str | None = None
    surface: dict[str, Any] | None = None
    in_speech: bool = False
    spoke: list[str] = field(default_factory=list)
    """What the venue was given to speak after it, in a speech venue."""
    spoke_again: str | None = None
    lost: list[str] | None = None
    """Whose seat became unidentified when the edge was stopped, once another has the seat."""

    def add(self, reply: Reply) -> None:
        self.replies.append(reply)
        self.replies.sort(key=lambda r: r.order)

    @property
    def answer(self) -> Reply | None:
        """The answer as it was first given. A yes gives it again, and is a reply of its own."""
        return next((r for r in self.replies if r.given is not None), None)


def shape_of(surface: dict[str, Any]) -> dict[str, Any]:
    anchor = surface.get("anchor")
    return {
        "shape": surface["shape"],
        **({"about": {anchor["kind"]: anchor["id"]}} if anchor else {}),
    }


def holds(wanted: dict[str, Any], shown: dict[str, Any]) -> bool:
    """A surface is as wanted. What it is about is held only where the scene says it."""
    return shown["shape"] == wanted["shape"] and (
        "about" not in wanted or (wanted["about"] or None) == shown.get("about")
    )


def judge(played: Played, told_the_meeting: list[str]) -> list[dict[str, Any]]:
    """Every expectation of a line: what was wanted, what the smith did, and whether it was met.

    `told_the_meeting` is everything the smith said to the meeting since the line was said.
    """
    answer = played.answer
    words = answer.words if answer else " ".join(r.words for r in played.replies)

    def said(names: list[str], among: str) -> list[str]:
        return [n for n in names if n.lower() in among.lower()]

    def one(name: str, wanted: Any) -> tuple[Any, bool]:
        match name:
            case "replies":
                got = bool(played.replies)
                return got, got == wanted
            case "says":
                return words or None, wanted.lower() in words.lower()
            case "names":
                got = said(wanted, words)
                return got, got == wanted
            case "names-none-of":
                # Said of nothing, it would hold of a smith that never replied.
                got = said(wanted, words)
                return got if words else None, bool(words) and not got
            case "given":
                got = answer.given if answer else None
                return got, got == wanted
            case "basis":
                got = answer.basis if answer else None
                return got, got is not None and sorted(got) == sorted(wanted)
            case "spoke":
                # In a text venue what is said is what is spoken.
                got = " ".join(played.spoke) if played.in_speech else words
                return got or None, wanted.lower() in got.lower()
            case "spoke-nothing":
                got = played.spoke if played.in_speech else [r.words for r in played.replies]
                return got, not got
            case "claims-again":
                # Not known, when no edge came: that is not that nobody has to claim again.
                return played.lost if played.lost is None else bool(played.lost), played.lost == []
            case "surface":
                got = played.surface or None
                return got, got is not None and holds(wanted, got)
            case _:
                got = said(wanted, " ".join(told_the_meeting))
                return got, not got

    results = []
    for name, wanted in played.line.expect.items():
        got, met = one(name, wanted)
        results.append({"expect": name, "wanted": wanted, "got": got, "met": met})
    return results


def report(scene: Scene, lines: list[Played]) -> dict[str, Any]:
    failure = first_failure(lines)
    return {
        "scene": scene.name,
        "result": "failed" if failure else "passed",
        "lines": [
            {
                "id": p.line.id,
                **said_or_stopped(p),
                "expectations": p.expectations,
            }
            for p in lines
        ],
        **({"failure": failure} if failure else {}),
    }


def said_or_stopped(p: Played) -> dict[str, Any]:
    if p.line.stops_edge:
        return {"edge": "stop", "at": p.at, "spokeAgainAt": p.spoke_again}
    return {
        "from": p.line.speaker,
        # As the scene has it: a claim code is never in a report.
        "says": p.line.says,
        "at": p.at,
        "replies": [r.json() for r in p.replies],
    }


def first_failure(lines: list[Played]) -> dict[str, Any] | None:
    for played in lines:
        if played.missed_cue:
            expected = f"cue: {played.line.cue}"
            return {"line": played.line.id, "expected": expected, "happened": played.missed_cue}
        for e in played.expectations:
            if not e["met"]:
                return {
                    "line": played.line.id,
                    "expected": f"{e['expect']}: {shown(e['wanted'])}",
                    "happened": f"{e['expect']}: {shown(e['got'])}",
                }
    return None


def shown(value: Any) -> str:
    if value is None or value == []:
        return "nothing"
    if isinstance(value, bool):
        return str(value).lower()
    return ", ".join(value) if isinstance(value, list) else str(value)
