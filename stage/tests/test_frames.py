import json

import pytest

from smith_stage import frames as f
from smith_stage import marks

AT = f.Time("2026-01-01T09:00:00+00:00")
EVERY = [
    (f.FROM_THE_SMITH, f.Join("The smith", "e-1")),
    (f.FROM_THE_SMITH, f.Speak("m/1", "orders runs", "<speak>orders runs</speak>", 10)),
    (f.FROM_THE_SMITH, f.Stop("m/1")),
    (f.FROM_THE_SMITH, f.Leave()),
    (f.FROM_THE_VENUE, f.Hello("m", "s-0", (f.Present("s-1", "Carol", AT),), ("s-1",), "en")),
    (f.FROM_THE_VENUE, f.Refused("held")),
    (f.FROM_THE_VENUE, f.SeatJoined("s-1", "Carol", AT)),
    (f.FROM_THE_VENUE, f.SeatLeft("s-1", AT)),
    (f.FROM_THE_VENUE, f.SpeechBegan("s-1", AT)),
    (f.FROM_THE_VENUE, f.SpeechEnded("s-1", AT)),
    (f.FROM_THE_VENUE, f.Heard("h-1", None, "hello", False, AT, AT)),
    (f.FROM_THE_VENUE, f.Spoken("m/1", "stopped", 4, AT, "seat-spoke")),
    (f.FROM_THE_VENUE, f.Spoken("m/1", "began", 0, AT)),
    (f.FROM_THE_VENUE, f.Removed("the host did")),
    (f.FROM_THE_VENUE, f.Closed()),
]


@pytest.mark.parametrize(("kinds", "frame"), EVERY)
def test_a_frame_is_read_as_it_was_written(kinds, frame):
    assert f.read(f.write(frame), kinds) == frame


def test_every_type_is_here():
    assert {type(frame) for _, frame in EVERY} == {
        *f.FROM_THE_SMITH.values(),
        *f.FROM_THE_VENUE.values(),
    }


def test_a_seat_the_venue_cannot_name_is_null_and_not_left_out():
    assert json.loads(f.write(f.Heard("h-1", None, "x", False, AT, AT)))["seat"] is None


@pytest.mark.parametrize(
    "sent",
    [
        "hello",
        "[]",
        "{}",
        '{"type": "speak"}',
        '{"type": "shout", "speech": "m/1"}',
        '{"type": ["stop"], "speech": "m/1"}',
        '{"type": "stop"}',
        '{"type": "stop", "speech": 1}',
        '{"type": "stop", "speech": "m/1", "sound": "UklGRg=="}',
        '{"type": "speak", "speech": "a", "words": "b", "marked": "c", "wait": true}',
        '{"type": "speak", "speech": "a", "words": "b", "marked": "c", "wait": -1}',
    ],
)
def test_what_is_no_frame_of_the_smiths_is_refused(sent):
    with pytest.raises(f.BadFrame):
        f.read(sent, f.FROM_THE_SMITH)


@pytest.mark.parametrize(
    "sent",
    [
        {"type": "stop", "speech": "m/1"},
        {"type": "refused", "why": "tired"},
        {"type": "seat.left", "seat": "s-1", "at": "yesterday"},
        {"type": "seat.left", "seat": "s-1", "at": "2026-01-01"},
        {"type": "spoken", "speech": "a", "state": "stopped", "characters": 1, "at": AT},
        {"type": "spoken", "speech": "a", "state": "sung", "characters": 1, "at": AT},
        {"type": "spoken", "speech": "a", "state": "began", "characters": 1.5, "at": AT},
        {
            "type": "heard",
            "utterance": "h",
            "seat": "s",
            "words": "x",
            "unclear": True,
            "began": AT,
            "ended": AT,
        },
        {
            "type": "hello",
            "meeting": "m",
            "seat": "s",
            "seats": [{"seat": "t"}],
            "speaking": [],
            "language": "en",
        },
    ],
)
def test_what_is_no_frame_of_the_venues_is_refused(sent):
    with pytest.raises(f.BadFrame):
        f.read(json.dumps(sent), f.FROM_THE_VENUE)


def test_marks_are_read_away():
    marked = (
        '<speak><emphasis level="moderate">orders</emphasis> has '
        '<say-as interpret-as="characters">o-17</say-as>.<break time="300ms"/> '
        '<sub alias="a and b">a &amp; b</sub> &lt;late&gt;</speak>'
    )
    assert marks.plain(marked) == "orders has o-17. a & b <late>"


@pytest.mark.parametrize(
    "marked",
    [
        "",
        "orders",
        "<speak>orders",
        "<speak>orders</speak> runs",
        "<speak></speak><speak></speak>",
        "<speak><speak>orders</speak></speak>",
        "<speak><voice>orders</voice></speak>",
        "<speak><emphasis>orders</emphasis></speak>",
        '<speak><emphasis level="moderate">orders</speak></emphasis>',
        '<speak>orders<break time="9000ms"/></speak>',
        "<speak>a & b</speak>",
        "<speak>a > b</speak>",
        "<speak>a < b</speak>",
        "<!-- x --><speak>orders</speak>",
    ],
)
def test_what_is_not_marked_as_the_interface_says_is_refused(marked):
    with pytest.raises(marks.NotMarks):
        marks.plain(marked)
