"""smith-stage: a text venue, and staged participants that play a written scene in it."""

import argparse
import asyncio
import contextlib
import json
import os
import sys
import threading
from collections.abc import AsyncIterator
from pathlib import Path
from typing import Any

import httpx

from smith_stage.check_venue import Checks
from smith_stage.person import Acting, Refused
from smith_stage.play import play
from smith_stage.scene import People, SceneRefused, parse_people, read
from smith_stage.server import application
from smith_stage.speech_seat import SpeechSeat
from smith_stage.speech_stage import EDGE, SpeechWith
from smith_stage.speech_venue import RATE, RULES, SpeechVenue

VENUE = "http://127.0.0.1:8088"


def main(argv: list[str] | None = None) -> None:
    asked = parser().parse_args(argv)
    try:
        sys.exit(asked.run(asked))
    except (SceneRefused, Refused, httpx.HTTPError, OSError) as e:
        print(f"smith-stage: {str(e) or type(e).__name__}", file=sys.stderr)
        sys.exit(2)
    except KeyboardInterrupt:
        sys.exit(130)


def parser() -> argparse.ArgumentParser:
    top = argparse.ArgumentParser(prog="smith-stage", description=__doc__)
    commands = top.add_subparsers(required=True, metavar="command")

    def command(name: str, run, does: str) -> argparse.ArgumentParser:
        made = commands.add_parser(name, help=does, description=does)
        made.set_defaults(run=run)
        return made

    p = command("play", run_play, "Play a scene. Exits 0 passed, 1 failed, 2 not played.")
    p.add_argument("scene", type=Path)
    p.add_argument("--people", type=Path, default=Path("people.yaml"))
    p.add_argument("--report", type=Path, help="write the report here and not to the output")
    p.add_argument("--venue", choices=("text", "speech"), default="text")
    p.add_argument("--edges", type=int, default=2, help="how many edges are kept running (2)")
    p.add_argument("--edge-command", default=EDGE, help=f"what starts one ({EDGE})")
    p.add_argument("--rate", type=float, default=200, help="characters spoken a second (200)")

    p = command("venue", run_venue, "Hold a text venue for people at terminals.")
    p.add_argument("--smith", required=True, help="the smith's address")
    p.add_argument("--port", type=int, default=8088)

    p = command("speech-venue", run_speech_venue, "Hold a stand-in speech venue. No sound.")
    p.add_argument("--port", type=int, default=8089)
    p.add_argument("--key", default="local", help="what a smith must have to join (local)")
    p.add_argument("--rate", type=float, default=RATE, help="characters spoken a second")
    p.add_argument("--break", dest="broken", choices=RULES, help="keep every rule but this one")

    p = command("check-venue", run_check_venue, "Hold a speech venue to the interface.")
    p.add_argument("--address", required=True, help="a meeting's address, for this check alone")
    p.add_argument("--key", required=True, help="what the venue gave the operator for the smith")
    p.add_argument("--seats", required=True, help="where the venue's routes for seats are")

    p = command("sit", run_sit, "Take a seat in a meeting: read what is said, type to say.")
    p.add_argument("--meeting", required=True)
    p.add_argument("--name", required=True)
    p.add_argument("--venue", default=VENUE, help="the text venue's address, or: speech")
    p.add_argument("--at", default="http://localhost:8089", help="the stand-in speech venue")

    p = command("invite", run_invite, "Invite the smith to a meeting, as a person.")
    p.add_argument("--as", dest="person", required=True)
    p.add_argument("--people", type=Path, default=Path("people.yaml"))
    p.add_argument("--venue", choices=("text", "speech"), default="text")
    p.add_argument("--at", help="the meeting's address, in a speech venue")

    p = command("claim", run_claim, "Start a claim as a person, and print its claim code.")
    p.add_argument("--meeting", required=True)
    p.add_argument("--as", dest="person", required=True)
    p.add_argument("--people", type=Path, default=Path("people.yaml"))
    return top


def run_play(asked: argparse.Namespace) -> int:
    scene, people = read(asked.scene, asked.people)
    if asked.edges < 1 or asked.rate <= 0:
        raise SceneRefused("--edges and --rate must be more than nothing")
    more = {"edges": asked.edges, "command": asked.edge_command, "rate": asked.rate}
    speech = SpeechWith.of(os.environ, **more) if asked.venue == "speech" else None
    told = asyncio.run(play(scene, people, speech=speech))
    text = json.dumps(told, indent=2, ensure_ascii=False)
    if asked.report:
        asked.report.write_text(text + "\n")
        print(told["result"])
    else:
        print(text)
    return 0 if told["result"] == "passed" else 1


def run_venue(asked: argparse.Namespace) -> int:
    import uvicorn

    key = os.environ.get("SMITH_VENUE_KEY")
    if not key:
        raise SceneRefused("SMITH_VENUE_KEY is not set: the smith admits a venue by it")
    app = application(asked.smith.rstrip("/"), key)
    uvicorn.run(app, host="127.0.0.1", port=asked.port, log_level="warning")
    return 0


def run_speech_venue(asked: argparse.Namespace) -> int:
    import uvicorn

    if asked.rate <= 0:
        raise SceneRefused("--rate must be more than nothing")
    app = SpeechVenue(asked.key, asked.rate, asked.broken).app()
    uvicorn.run(app, host="127.0.0.1", port=asked.port, log_level="warning")
    return 0


def run_check_venue(asked: argparse.Namespace) -> int:
    async def check() -> int:
        broken = 0
        async for kept in Checks(asked.address, asked.key, asked.seats).every():
            print(kept, flush=True)
            broken += kept.broken is not None
        return 1 if broken else 0

    try:
        return asyncio.run(check())
    except ValueError as e:
        raise SceneRefused(str(e)) from e


def run_sit(asked: argparse.Namespace) -> int:
    if asked.venue == "speech":
        asyncio.run(sit_in_speech(asked.at.rstrip("/"), asked.meeting, asked.name))
    else:
        asyncio.run(sit(asked.venue.rstrip("/"), asked.meeting, asked.name))
    return 0


async def sit_in_speech(at: str, meeting: str, name: str) -> None:
    """What is typed is said from the seat, for as long as saying it would take."""

    def heard(told: dict[str, Any]) -> None:
        match told:
            case {"state": "began", "marked": marked}:
                print(f"the smith: {marked}", flush=True)
            case {"state": "stopped", "characters": characters}:
                print(f"(the smith stopped after {characters} characters)", flush=True)
            case {"words": words} if "state" not in told:
                print(f"{told['from']}: {words}", flush=True)

    async with SpeechSeat(at, meeting, name) as seat:
        seat.listeners.append(heard)
        typing = asyncio.create_task(says_typed(seat))
        ended = asyncio.create_task(seat.ended())
        await asyncio.wait({typing, ended}, return_when=asyncio.FIRST_COMPLETED)
        for task in (typing, ended):
            task.cancel()
        for result in await asyncio.gather(typing, ended, return_exceptions=True):
            if isinstance(result, Exception):
                raise result


async def says_typed(seat: SpeechSeat) -> None:
    lines = typed_lines()
    while line := await lines.get():
        if line.strip():
            await seat.say(line.strip())


async def sit(venue: str, meeting: str, name: str) -> None:
    """Until there is no more to say, or the venue ends."""
    async with (
        httpx.AsyncClient(base_url=f"{venue}/meetings/{meeting}", timeout=None) as http,
        http.stream("GET", "/sit", params={"name": name}) as answer,
    ):
        answer.raise_for_status()
        heard = (json.loads(d[5:]) async for d in answer.aiter_lines() if d.startswith("data:"))
        mine = await anext(heard)
        both = {asyncio.create_task(listened(heard)), asyncio.create_task(typed(http, mine))}
        done, still = await asyncio.wait(both, return_when=asyncio.FIRST_COMPLETED)
        for task in still:
            task.cancel()
        await asyncio.gather(*still, return_exceptions=True)
        for task in done:
            task.result()


async def listened(heard: AsyncIterator[dict[str, Any]]) -> None:
    async for said in heard:
        print(f"{said['speaker']}: {said['words']}", flush=True)


def typed_lines() -> asyncio.Queue[str]:
    """What is typed, line by line, and nothing once there is no more to read."""
    loop, lines = asyncio.get_running_loop(), asyncio.Queue[str]()

    def reads() -> None:
        with contextlib.suppress(RuntimeError):  # the loop has ended, and the seat with it
            while line := sys.stdin.readline():
                loop.call_soon_threadsafe(lines.put_nowait, line)
            loop.call_soon_threadsafe(lines.put_nowait, "")

    # A daemon, so that a venue that ends is not waited out by a read of the terminal.
    threading.Thread(target=reads, daemon=True).start()
    return lines


async def typed(http: httpx.AsyncClient, mine: dict[str, Any]) -> None:
    lines = typed_lines()
    while line := await lines.get():
        if line.strip():
            said = await http.post(
                f"/seats/{mine['seat']}/say",
                content=line.strip(),
                headers={"authorization": f"Bearer {mine['key']}"},
            )
            if said.status_code == 400:
                print("(the smith did not take that: it is too long)", file=sys.stderr)
            else:
                said.raise_for_status()


def somebody(asked: argparse.Namespace) -> tuple[Acting, People]:
    people = parse_people(asked.people.read_text())
    if asked.person not in people.people:
        raise SceneRefused(f"{asked.person} is not in {asked.people}")
    return Acting(people.people[asked.person], people), people


def run_invite(asked: argparse.Namespace) -> int:
    if (asked.venue == "speech") != bool(asked.at):
        raise SceneRefused("--at is the meeting's address in a speech venue, and goes with one")

    async def invite() -> str:
        async with somebody(asked)[0] as person:
            return await person.invite(at=asked.at)

    print(asyncio.run(invite()))
    return 0


def run_claim(asked: argparse.Namespace) -> int:
    async def claim() -> None:
        async with somebody(asked)[0] as person:
            started = await person.start_claim(asked.meeting)
            print(f"Give the smith leave under the code {started['leaveCode']}", flush=True)
            if address := started.get("leaveAddress"):
                print(f"at {address}", flush=True)
            code = await person.claim_code(asked.meeting, started["claim"], within=600)
            print(f"Then say from your seat: {code}")

    asyncio.run(claim())
    return 0
