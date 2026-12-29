"""What a scene in speech is played with: the stand-in venue, edges as they are run, and an ear."""

import asyncio
import contextlib
import json
import os
import shlex
import signal
import threading
import uuid
from collections.abc import Callable, Mapping
from dataclasses import dataclass
from typing import Any
from urllib.parse import urlsplit

import httpx
import uvicorn

from smith_stage.person import Refused
from smith_stage.scene import People
from smith_stage.speech_seat import SpeechSeat, parts
from smith_stage.speech_venue import SpeechVenue
from smith_stage.venue import now

HOST = "ws://localhost:8089"
"""Where the venue is, when SMITH_SPEECH_VENUES does not say: the smith joins only one it lists."""

EDGE = "uv run --project edge smith-edge"

STARTS_WITHIN = 30.0


@dataclass(frozen=True)
class SpeechWith:
    """How a scene is played in speech."""

    host: str = HOST
    key: str = "local"
    edges: int = 2
    command: str = EDGE
    rate: float = 200.0

    @staticmethod
    def of(env: Mapping[str, str], **more: Any) -> "SpeechWith":
        """By the settings an edge has, which are what the edges of the scene are given too."""
        listed = [v.strip() for v in env.get("SMITH_SPEECH_VENUES", HOST).split(",") if v.strip()]
        return SpeechWith(listed[0].rstrip("/"), env.get("SMITH_SPEECH_VENUE_KEY", "local"), **more)


class Edge:
    """One edge, a process group of its own: what starts it may be a program that starts it."""

    def __init__(self, process: asyncio.subprocess.Process) -> None:
        self.process = process
        self.has: str | None = None
        self.last = ""
        self.reading = asyncio.create_task(self._read())

    async def _read(self) -> None:
        async for line in self.process.stderr:
            self.last = line.decode(errors="replace").strip()
            if " has the seat in " in self.last:
                self.has = self.last.rpartition(" ")[2]

    def kill(self) -> None:
        with contextlib.suppress(ProcessLookupError, PermissionError):
            os.killpg(self.process.pid, signal.SIGKILL)


class SpeechStage:
    """One meeting in a venue of the scene's own. `spoken` is what the venue was given to speak."""

    def __init__(self, how: SpeechWith, people: People, told: Callable[[], None]) -> None:
        self.how = how
        self.people = people
        self.told = told
        self.address = f"{how.host}/meetings/{uuid.uuid4()}"
        self.at, self.room = parts(self.address)
        self.spoken: list[dict[str, Any]] = []
        self.edges: list[Edge] = []
        self._seats: list[SpeechSeat] = []
        self._server: uvicorn.Server | None = None
        self._tasks: list[asyncio.Task[None]] = []

    async def __aenter__(self) -> "SpeechStage":
        try:
            await self._open()
            self._tasks = [asyncio.create_task(self._keep()), asyncio.create_task(self._listen())]
        except BaseException:
            await self.__aexit__()
            raise
        return self

    async def __aexit__(self, *_: object) -> None:
        for task in self._tasks:
            task.cancel()
        await asyncio.gather(*self._tasks, return_exceptions=True)
        for edge in self.edges:
            edge.kill()
        for edge in self.edges:
            await edge.process.wait()
            edge.reading.cancel()
        for seat in self._seats:
            await seat.__aexit__()
        if self._server:
            self._server.should_exit = True
            await asyncio.to_thread(self._thread.join, 5)

    async def _open(self) -> None:
        where = urlsplit(self.how.host)
        if where.scheme != "ws" or where.hostname not in ("localhost", "127.0.0.1"):
            raise Refused(f"the stage's own speech venue is on this machine, not at {where.netloc}")
        app = SpeechVenue(self.how.key, self.how.rate).app()
        # A thread of its own, so that the scene is played as punctually as it would be apart.
        self._server = uvicorn.Server(
            uvicorn.Config(
                app,
                host="127.0.0.1",
                port=where.port or 80,
                log_level="error",
                timeout_graceful_shutdown=1,
            )
        )
        self._thread = threading.Thread(target=self._serve, daemon=True)
        self._thread.start()
        while not self._server.started:
            if not self._thread.is_alive():
                self._server = None
                raise Refused(f"the speech venue could not be held at {self.how.host}")
            await asyncio.sleep(0.02)

    def _serve(self) -> None:
        with contextlib.suppress(SystemExit):
            self._server.run()

    # ── The edges ──────────────────────────────────────────────────────────

    async def _keep(self) -> None:
        """As whatever runs the edges does: one that is gone is replaced."""
        while True:
            self.edges = [e for e in self.edges if e.process.returncode is None]
            while len(self.edges) < self.how.edges:
                self.edges.append(await self._start())
            await asyncio.sleep(0.1)

    async def _start(self) -> Edge:
        env = {
            **os.environ,
            "SMITH_URL": self.people.smith,
            "SMITH_VENUE_KEY": self.people.venue_key,
            "SMITH_SPEECH_VENUES": self.how.host,
            "SMITH_SPEECH_VENUE_KEY": self.how.key,
        }
        command = shlex.split(self.how.command)
        process = await asyncio.create_subprocess_exec(
            *command,
            env=env,
            stdin=asyncio.subprocess.DEVNULL,
            stdout=asyncio.subprocess.DEVNULL,
            stderr=asyncio.subprocess.PIPE,
            start_new_session=True,
        )
        return Edge(process)

    def stop_edge(self, meeting: str) -> str:
        """Kills the edge that has the seat where it stands, and answers when."""
        holder = next((e for e in self.edges if e.has == meeting), None)
        if not holder:
            raise Refused("no edge of the stage has the seat: is another running?")
        holder.kill()
        return now()

    # ── Seats, and what is spoken ──────────────────────────────────────────

    async def join(self, name: str) -> SpeechSeat:
        seat = await SpeechSeat(self.at, self.room, name).__aenter__()
        self._seats.append(seat)
        return seat

    async def _listen(self) -> None:
        quiet = httpx.Timeout(10, read=60)
        async with httpx.AsyncClient(timeout=quiet) as http:
            while True:
                with contextlib.suppress(httpx.HTTPError):
                    after = {"after": len(self.spoken)}
                    at = f"{self.at}/meetings/{self.room}/spoken"
                    async with http.stream("GET", at, params=after) as answer:
                        async for line in answer.aiter_lines():
                            if line.startswith("data:"):
                                self.spoken.append(json.loads(line.removeprefix("data:")))
                                self.told()
                await asyncio.sleep(0.1)

    def of(self, speech: str) -> list[dict[str, Any]]:
        return [s for s in self.spoken if s["speech"] == speech]
