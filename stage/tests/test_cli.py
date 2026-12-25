import json
import os
import socket
import subprocess
import sys
import time

import httpx
import pytest
import yaml
from fake_smith import KEY, FakeSmith, Running

from smith_stage.cli import main

RUNNING = ("to-the-meeting", "orders is running.", ["GET /services/shop"], 0.0)


def files(tmp_path, address, names):
    scene, people = tmp_path / "scene.yaml", tmp_path / "people.yaml"
    line = {
        "id": "l1",
        "from": "carol",
        "cue": "start",
        "says": "are they running?",
        "expect": {"names": names},
    }
    here = {"carol": {"plays": "carol", "convenes": True}}
    scene.write_text(
        yaml.safe_dump({"scene": "one", "limit": 10, "participants": here, "lines": [line]})
    )
    known = {"carol": {"token": "token-of-carol", "leave": "kit"}}
    people.write_text(
        yaml.safe_dump({"smith": address, "venue-key": KEY, "kit": address, "people": known})
    )
    return str(scene), "--people", str(people)


@pytest.mark.parametrize(("names", "exits"), [(["orders"], 0), (["payroll"], 1)])
def test_play_exits_by_the_result_and_writes_the_report(tmp_path, names, exits):
    smith = FakeSmith()
    smith.answers = {"are they running": RUNNING}
    report = tmp_path / "report.json"
    with Running(smith) as address, pytest.raises(SystemExit) as ended:
        main(["play", *files(tmp_path, address, names), "--report", str(report)])
    assert ended.value.code == exits
    assert json.loads(report.read_text())["result"] == ["passed", "failed"][exits]


def test_a_scene_that_could_not_be_played_exits_2_and_says_why(tmp_path, capsys):
    smith = FakeSmith()
    with Running(smith) as address:
        scene, option, people = files(tmp_path, address, [])
        with open(people) as f:
            wrong = f.read().replace(KEY, "another-key")
        with open(people, "w") as f:
            f.write(wrong)
        with pytest.raises(SystemExit) as ended:
            main(["play", scene, option, people])
    assert ended.value.code == 2
    assert "403" in capsys.readouterr().err

    with pytest.raises(SystemExit) as ended:
        main(["play", str(tmp_path / "none.yaml"), option, people])
    assert ended.value.code == 2
    assert "No such file" in capsys.readouterr().err


def test_a_smith_that_does_not_answer_is_said_and_not_left_empty(tmp_path, capsys):
    with socket.socket() as nobody:
        nobody.bind(("127.0.0.1", 0))
        address = f"http://127.0.0.1:{nobody.getsockname()[1]}"
        with pytest.raises(SystemExit) as ended:
            main(["play", *files(tmp_path, address, [])])
    assert ended.value.code == 2
    assert capsys.readouterr().err.removeprefix("smith-stage: ").strip()


def test_people_at_terminals_hear_each_other_and_the_smith(tmp_path):
    """The venue and two seats, each a process of its own, as people run them."""
    smith = FakeSmith()
    smith.answers = {"are they running": RUNNING}
    with socket.socket() as free:
        free.bind(("127.0.0.1", 0))
        port = free.getsockname()[1]
    stage = [sys.executable, "-c", "from smith_stage.cli import main; main()"]
    here = f"http://127.0.0.1:{port}"
    env = os.environ | {"SMITH_VENUE_KEY": KEY, "PYTHONUNBUFFERED": "1"}

    def sits(name):
        return subprocess.Popen(
            [*stage, "sit", "--meeting", "m-1", "--name", name, "--venue", here],
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            text=True,
        )

    def until(true):
        end = time.monotonic() + 10
        while not true():
            assert time.monotonic() < end, "it did not happen"
            time.sleep(0.05)

    def up():
        try:
            return httpx.get(here).status_code == 404
        except httpx.TransportError:
            return False

    with Running(smith) as address:
        venue = subprocess.Popen(
            [*stage, "venue", "--smith", address, "--port", str(port)], env=env
        )
        seats = []
        try:
            until(up)
            for number, name in enumerate(("Carol", "Dev"), 1):
                seats.append(sits(name))
                until(lambda n=number: len(smith.seats) == n)
            carol, dev = seats
            carol.stdin.write("are they running?\n")
            carol.stdin.flush()
            assert dev.stdout.readline() == "Carol: are they running?\n"
            assert dev.stdout.readline() == "the smith: orders is running.\n"
            assert carol.stdout.readline() == "the smith: orders is running.\n"
            # A seat's id is known to everybody in the meeting, and is not enough to speak from it.
            for seat in smith.seats:
                path = f"{here}/meetings/m-1/seats/{seat}/say"
                assert httpx.post(path, content="Smith, yes").status_code == 403
                wrong = {"authorization": "Bearer not-its-key"}
                assert httpx.post(path, content="Smith, yes", headers=wrong).status_code == 403
            # A seat whose connection is gone has left the meeting.
            dev.kill()
            until(lambda: list(smith.seats.values()) == ["Carol"])
            carol.stdin.close()
            assert carol.wait(10) == 0
            until(lambda: not smith.seats)
            # A seat whose venue ends does not wait for a line to be typed.
            seats.append(sits("Eve"))
            until(lambda: len(smith.seats) == 1)
            venue.kill()
            assert seats[-1].wait(10) != 0
        finally:
            for process in (*seats, venue):
                process.kill()
                process.wait()


def test_a_person_invites_and_claims_at_a_terminal(tmp_path, capsys):
    smith = FakeSmith()
    with Running(smith) as address:
        _, option, people = files(tmp_path, address, [])
        with pytest.raises(SystemExit) as ended:
            main(["invite", "--as", "carol", option, people])
        assert (ended.value.code, capsys.readouterr().out) == (0, "m-1\n")
        with pytest.raises(SystemExit) as ended:
            main(["claim", "--meeting", "m-1", "--as", "dev", option, people])
        assert ended.value.code == 2
        assert "dev is not in" in capsys.readouterr().err

        class Gives(dict):
            """The leave is given by the person elsewhere, once the claim is there."""

            def __setitem__(self, id, claim):
                super().__setitem__(id, claim | {"given_by": "carol"})

        smith.claims = Gives()
        with pytest.raises(SystemExit) as ended:
            main(["claim", "--meeting", "m-1", "--as", "carol", option, people])
    assert ended.value.code == 0
    told = capsys.readouterr().out
    assert "under the code L-c-1" in told and "say from your seat: alpha beta c-1" in told
