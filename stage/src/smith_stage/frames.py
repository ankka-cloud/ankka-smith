"""The frames of the interface between a speech venue and the smith, each checked as it is read."""

import json
import re
import types
from dataclasses import MISSING, dataclass, fields, is_dataclass
from datetime import datetime
from typing import Any, Union, get_args, get_origin, get_type_hints

PROTOCOL = "ankka.venue.v1"

BEGAN, FINISHED, STOPPED, REFUSED = "began", "finished", "stopped", "refused"
SEAT_SPOKE, SEAT_JOINED, ASKED, LEFT = "seat-spoke", "seat-joined", "asked", "left"
MARKS, AGAIN = "marks", "again"

WHY_STOPPED = (SEAT_SPOKE, SEAT_JOINED, ASKED, LEFT)
WHY_REFUSED = (MARKS, AGAIN)
NO_SEAT = ("held", "closed", "not-admitted")


class BadFrame(Exception):
    """What was sent is not a frame of the interface, and why."""


class Time(str):
    """A time as it is written in a frame."""


@dataclass(frozen=True)
class Present:
    seat: str
    name: str
    since: Time


# ── What the smith tells the venue ─────────────────────────────────────────


@dataclass(frozen=True)
class Join:
    name: str
    participant: str


@dataclass(frozen=True)
class Speak:
    speech: str
    words: str
    marked: str
    wait: float


@dataclass(frozen=True)
class Stop:
    speech: str


@dataclass(frozen=True)
class Leave:
    pass


# ── What the venue tells the smith ─────────────────────────────────────────


@dataclass(frozen=True)
class Hello:
    meeting: str
    seat: str
    seats: tuple[Present, ...]
    speaking: tuple[str, ...]
    language: str


@dataclass(frozen=True)
class Refused:
    why: str


@dataclass(frozen=True)
class SeatJoined:
    seat: str
    name: str
    since: Time


@dataclass(frozen=True)
class SeatLeft:
    seat: str
    at: Time


@dataclass(frozen=True)
class SpeechBegan:
    seat: str
    at: Time


@dataclass(frozen=True)
class SpeechEnded:
    seat: str
    at: Time


@dataclass(frozen=True)
class Heard:
    utterance: str
    seat: str | None
    words: str
    unclear: bool
    began: Time
    ended: Time


@dataclass(frozen=True)
class Spoken:
    speech: str
    state: str
    characters: int
    at: Time
    why: str | None = None


@dataclass(frozen=True)
class Removed:
    why: str


@dataclass(frozen=True)
class Closed:
    pass


FROM_THE_SMITH = {"join": Join, "speak": Speak, "stop": Stop, "leave": Leave}
FROM_THE_VENUE = {
    "hello": Hello,
    "refused": Refused,
    "seat.joined": SeatJoined,
    "seat.left": SeatLeft,
    "speech.began": SpeechBegan,
    "speech.ended": SpeechEnded,
    "heard": Heard,
    "spoken": Spoken,
    "removed": Removed,
    "closed": Closed,
}
_NAMES = {made: name for name, made in {**FROM_THE_SMITH, **FROM_THE_VENUE}.items()}


def write(frame: Any) -> str:
    body: dict[str, Any] = {"type": _NAMES[type(frame)]}
    for f in fields(frame):
        value = getattr(frame, f.name)
        # `why` is there only with a state that has one; the seat of `heard` is there and null.
        if value is None and f.default is None:
            continue
        body[f.name] = _plain(value)
    return json.dumps(body, ensure_ascii=False)


def read(text: str, kinds: dict[str, type]) -> Any:
    try:
        body = json.loads(text)
    except ValueError as e:
        raise BadFrame(f"it is not JSON: {e}") from e
    if not isinstance(body, dict):
        raise BadFrame("it is not one JSON object")
    kind = body.pop("type", None)
    if not isinstance(kind, str) or kind not in kinds:
        raise BadFrame(f"{kind!r} is not a type of frame sent this way")
    frame = _made(kinds[kind], body, kind)
    _known(frame)
    return frame


def _plain(value: Any) -> Any:
    if isinstance(value, tuple):
        return [_plain(v) for v in value]
    if is_dataclass(value):
        return {f.name: _plain(getattr(value, f.name)) for f in fields(value)}
    return value


def _made(kind: type, body: Any, where: str) -> Any:
    if not isinstance(body, dict):
        raise BadFrame(f"{where} is not a JSON object")
    known = {f.name: f for f in fields(kind)}
    unknown = sorted(body.keys() - known.keys())
    if unknown:
        raise BadFrame(f"{where} has {', '.join(unknown)}, which is not a field of it")
    missing = sorted(n for n, f in known.items() if f.default is MISSING and n not in body)
    if missing:
        raise BadFrame(f"{where} has no {', '.join(missing)}")
    hints = get_type_hints(kind)
    return kind(**{n: _value(hints[n], v, f"{n} of {where}") for n, v in body.items()})


def _value(hint: Any, value: Any, where: str) -> Any:
    if get_origin(hint) in (Union, types.UnionType):
        if value is None:
            return None
        hint = next(a for a in get_args(hint) if a is not type(None))
    if get_origin(hint) is tuple:
        if not isinstance(value, list):
            raise BadFrame(f"{where} is not a list")
        return tuple(_value(get_args(hint)[0], v, where) for v in value)
    if is_dataclass(hint):
        return _made(hint, value, where)
    if hint is Time:
        return Time(_time(value, where))
    # True is an int to Python, and no number here.
    right = (int, float) if hint is float else hint
    if not isinstance(value, right) or (hint is not bool and isinstance(value, bool)):
        raise BadFrame(f"{where} is not {hint.__name__}")
    return value


_RFC_3339 = re.compile(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?(Z|[+-]\d\d:\d\d)")


def _time(value: Any, where: str) -> str:
    if not isinstance(value, str) or not _RFC_3339.fullmatch(value):
        raise BadFrame(f"{where} is not a time")
    try:
        datetime.fromisoformat(value)
    except ValueError as e:
        raise BadFrame(f"{where} is not a time") from e
    return value


def _known(frame: Any) -> None:
    """What the types do not say: the words a field may hold, and what goes with what."""
    match frame:
        case Refused(why) if why not in NO_SEAT:
            raise BadFrame(f"{why!r} is not why a venue gives no seat")
        case Heard(words=words, unclear=True) if words:
            raise BadFrame("what could not be made out has no words")
        case Spoken(state=state, why=why):
            whys = {STOPPED: WHY_STOPPED, REFUSED: WHY_REFUSED, BEGAN: (None,), FINISHED: (None,)}
            if state not in whys:
                raise BadFrame(f"{state!r} is not a state of speech")
            if why not in whys[state]:
                raise BadFrame(f"{why!r} is not why speech is {state}")
            if frame.characters < 0:
                raise BadFrame("fewer than no characters are spoken")
        case Speak(wait=wait) if not 0 <= wait < float("inf"):
            raise BadFrame("a wait is a number of seconds")
