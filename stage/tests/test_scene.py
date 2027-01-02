from pathlib import Path

import pytest
import yaml

from smith_stage.scene import Cue, SceneRefused, parse, parse_people, read

CONTRACT = """
scene: who may hear about payroll
limit: 120s
addressing: by name
participants:
  carol: {plays: carol, convenes: true}
  dev:   {plays: dev}
  sam:   {}
lines:
  - id: l1
    from: carol
    cue: start
    says: "Smith, which services of shop are running?"
    expect:
      replies: true
      given: to-the-meeting
      names: [orders, stock]
      basis: ["GET /services/shop"]
      surface: {shape: estate, about: {project: shop}}
  - id: l2
    from: dev
    cue: {reply-to: l1}
    says: "Smith, what about payroll?"
    expect:
      given: to-the-asker-alone
      meeting-names-none-of: [payroll]
"""

PEOPLE = """
smith: https://smith.example.test/
venue-key: env:SMITH_VENUE_KEY
people:
  carol: {token: env:CAROL_TOKEN, leave: control-plane}
  dev:   {token: plain, leave: local}
control-plane: https://api.example.test
"""


def changed(**keys):
    return yaml.safe_dump({**yaml.safe_load(CONTRACT), **keys})


def with_line(**keys):
    lines = yaml.safe_load(CONTRACT)["lines"]
    line = {**lines[1], **keys}
    return changed(lines=[lines[0], {k: v for k, v in line.items() if v is not None}])


def test_the_contracts_scene_is_read():
    scene = parse(CONTRACT)
    assert (scene.name, scene.limit, scene.addressing) == (
        "who may hear about payroll",
        120,
        "by name",
    )
    assert scene.convener.name == "carol"
    assert scene.participants["sam"].plays is None
    assert [line.cue for line in scene.lines] == [Cue("start"), Cue("reply-to", "l1")]
    assert scene.lines[1].expect["meeting-names-none-of"] == ["payroll"]


def test_every_cue_of_the_contract_is_read():
    assert parse(with_line(cue="reply")).lines[1].cue == Cue("reply")
    assert parse(with_line(cue={"surface": "service"})).lines[1].cue == Cue("surface", "service")
    assert parse(with_line(cue={"after": 5})).lines[1].cue == Cue("after", 5)


def test_a_participant_whose_claim_code_is_a_line_takes_their_seat_then():
    scene = parse(with_line(says="{claim-code}", expect=None))
    assert scene.arrives_late("dev") and not scene.arrives_late("carol")


def stops(**changes):
    """The contract's scene with an edge that stops in place of its second line."""
    top = yaml.safe_load(with_line())
    stop = {"id": "e1", "edge": "stop", "cue": {"speaking": "l1"}, **changes}
    top["lines"] = [top["lines"][0], stop]
    return yaml.safe_dump(top)


def test_what_a_scene_in_speech_may_add_is_read():
    line = parse(with_line(heard={"part": 0.5}, expect={"spoke-nothing": True})).lines[1]
    assert line.heard == {"part": 0.5} and line.expect == {"spoke-nothing": True}
    assert parse(with_line(cue={"with": "l1"})).lines[1].cue.kind == "with"
    assert parse(with_line(cue="spoken")).lines[1].cue.of is None
    stop = parse(stops(expect={"claims-again": False})).lines[1]
    assert stop.stops_edge and (stop.cue.kind, stop.cue.of) == ("speaking", "l1")


@pytest.mark.parametrize(
    ("text", "what"),
    [
        (stops(), "e1 has edge"),
        (with_line(heard={"unclear": True}), "l2 has heard"),
        (with_line(cue={"with": "l1"}), "l2 has with"),
    ],
)
def test_what_only_a_speech_venue_can_play_is_known(text, what):
    assert what in parse(text).only_in_speech


def test_a_scene_for_a_text_venue_has_nothing_only_a_speech_venue_plays():
    assert parse(with_line(cue="spoken", expect={"spoke": "x"})).only_in_speech is None


@pytest.mark.parametrize(
    ("text", "why"),
    [
        ("scene: [", "not YAML"),
        ("[]", "must be a mapping"),
        ("scene: x", "needs limit, lines, participants"),
        (changed(sceen=1), "sceen, which is not a key"),
        (changed(limit="soon"), "limit must be a number of seconds"),
        (changed(limit=0), "limit must be a number of seconds"),
        (changed(addressing="by shouting"), "addressing must be one of"),
        (
            changed(participants={"carol": {"plays": "carol"}}),
            "exactly one convener, and this has 0",
        ),
        (
            changed(
                participants={
                    "carol": {"plays": "carol", "convenes": True},
                    "dev": {"plays": "dev", "convenes": True},
                }
            ),
            "exactly one convener, and this has 2",
        ),
        (changed(participants={"carol": {"convenes": True}}), "the convener must play a person"),
        (
            changed(
                participants={
                    "carol": {"plays": "carol", "convenes": True},
                    "dev": {"plays": "carol"},
                }
            ),
            "play the same person",
        ),
        (changed(lines=[]), "a line in it"),
        (with_line(id="l1"), "l1 is there twice"),
        (with_line(**{"from": "eve"}), "eve, who is not a participant"),
        (with_line(says=" "), "says nothing"),
        (with_line(says="{claim-code}", **{"from": "sam"}), "sam plays no person"),
        (with_line(cue={"reply-to": "l9"}), "a reply to l9"),
        (with_line(cue={"reply-to": "l2"}), "a reply to l2"),
        (with_line(cue={"surface": "moon"}), "the shape moon"),
        (with_line(cue={"after": "a while"}), "number of seconds"),
        (with_line(cue="later"), "a cue that is not one"),
        (with_line(cue={"later": 1}), "the cue later"),
        (with_line(cue=None), "line 2 needs cue"),
        (with_line(expect={"sings": True}), "sings, which is not a key"),
        (with_line(expect={"given": "to-nobody"}), "given, which must be one of"),
        (with_line(expect={"names": "orders"}), "names, which must be a list"),
        (with_line(expect={"replies": "yes"}), "replies, which must be true or false"),
        (with_line(expect={"replies": False, "says": "x"}), "expects no reply, and something"),
        (with_line(expect={"surface": {"shape": "moon"}}), "surface, which must be"),
        (with_line(cue={"spoken": "l9"}), "a reply to l9"),
        (with_line(cue={"speaking": "l2"}), "a reply to l2"),
        (with_line(cue={"with": "l9"}), "said with l9, which is not the line before it"),
        (with_line(heard={}), "heard in part or is unclear"),
        (with_line(heard={"part": 0.5, "unclear": True}), "heard in part or is unclear"),
        (with_line(heard={"unclear": False}), "can only be true"),
        (with_line(heard={"part": 1}), "not between 0 and 1"),
        (with_line(heard={"part": True}), "not between 0 and 1"),
        (with_line(heard={"loud": 1}), "loud, which is not a key"),
        (with_line(expect={"spoke": 1}), "spoke, which must be text"),
        (with_line(expect={"spoke-nothing": False}), "spoke-nothing, which must be true"),
        (with_line(expect={"spoke-nothing": True, "spoke": "x"}), "nothing to be spoken, and"),
        (with_line(expect={"replies": False, "spoke": "x"}), "expects no reply, and something"),
        (with_line(expect={"claims-again": False}), "which an edge: stop does"),
        (stops(edge="start"), "an edge that does not stop"),
        (stops(says="x"), "says, which is not a key"),
        (stops(id="l1"), "l1 is there twice"),
        (stops(expect={"replies": False}), "it expects claims-again"),
        (stops(expect={"claims-again": True}), "claims-again, which must be false"),
        (stops(cue={"with": "l1"}), "not said with a line"),
    ],
)
def test_a_scene_that_cannot_be_played_is_refused_with_why(text, why):
    with pytest.raises(SceneRefused, match=why):
        parse(text)


def test_a_people_file_takes_its_secrets_from_the_environment_and_shows_none():
    people = parse_people(PEOPLE, {"SMITH_VENUE_KEY": "k-123", "CAROL_TOKEN": "t-456"})
    assert people.smith == "https://smith.example.test"
    assert people.venue_key == "k-123"
    assert people.people["carol"].token == "t-456"
    assert "k-123" not in repr(people) and "t-456" not in repr(people)


@pytest.mark.parametrize(
    ("text", "why"),
    [
        (PEOPLE, "SMITH_VENUE_KEY, which is not set"),
        (PEOPLE.replace("local", "asking"), "leave must be one of"),
        (PEOPLE.replace("local", "kit"), "answers by kit: say where"),
        (PEOPLE.replace("smith:", "smiths:"), "needs smith"),
    ],
)
def test_a_people_file_that_cannot_be_used_is_refused_with_why(text, why):
    env = {"CAROL_TOKEN": "t"} | ({} if "not set" in why else {"SMITH_VENUE_KEY": "k"})
    with pytest.raises(SceneRefused, match=why):
        parse_people(text, env)


def test_a_scene_that_plays_nobody_the_people_file_has_is_refused(tmp_path: Path):
    scene, people = tmp_path / "scene.yaml", tmp_path / "people.yaml"
    scene.write_text(CONTRACT)
    people.write_text(PEOPLE.replace("env:SMITH_VENUE_KEY", "k").replace("env:CAROL_TOKEN", "t"))
    assert read(scene, people)[0].name == "who may hear about payroll"
    people.write_text(people.read_text().replace("dev:", "eve:"))
    with pytest.raises(SceneRefused, match="dev plays dev, who is not in the people file"):
        read(scene, people)
    with pytest.raises(SceneRefused, match="No such file"):
        read(tmp_path / "none.yaml", people)


@pytest.mark.parametrize("path", sorted(Path(__file__).parents[1].glob("scenes/*.yaml")), ids=str)
def test_every_scene_kept_here_can_be_played(path: Path):
    assert parse(path.read_text()).lines
