import asyncio
import contextlib
import json
import threading
import time
from collections.abc import Callable

import httpx
import pytest
import uvicorn
from fake_smith import FakeSmith
from smith_stage.speech_venue import SpeechVenue

VENUE_KEY = "for-the-smith"


class Serving:
    """A program that serves, at an address of its own."""

    def __init__(self, app) -> None:
        settings = uvicorn.Config(app, port=0, log_level="error", timeout_graceful_shutdown=1)
        self._server = uvicorn.Server(settings)
        self._thread = threading.Thread(target=self._server.run, daemon=True)

    def __enter__(self) -> str:
        self._thread.start()
        while not self._server.started:
            time.sleep(0.01)
        return f"127.0.0.1:{self._server.servers[0].sockets[0].getsockname()[1]}"

    def __exit__(self, *_: object) -> None:
        self._server.should_exit = True
        self._thread.join(5)


class Sitter:
    """Somebody with a seat in the stand-in venue."""

    def __init__(self, http: httpx.AsyncClient, name: str) -> None:
        self.name = name
        self._http = http

    async def __aenter__(self) -> "Sitter":
        self._stream = self._http.stream("GET", "/sit", params={"name": self.name})
        answer = await self._stream.__aenter__()
        self._lines = answer.aiter_lines()
        async for line in self._lines:
            if line.startswith("data:"):
                mine = json.loads(line[5:])
                self.seat, self.key = mine["seat"], mine["key"]
                break
        return self

    async def __aexit__(self, *_: object) -> None:
        with contextlib.suppress(httpx.HTTPError, RuntimeError):
            await self._stream.__aexit__(None, None, None)

    async def _do(self, method: str, what: str, **more) -> httpx.Response:
        done = await self._http.request(
            method,
            f"/seats/{self.seat}{what}",
            headers={"authorization": f"Bearer {self.key}"},
            **more,
        )
        done.raise_for_status()
        return done

    async def say(self, words: str, **how) -> str:
        asked = {"for": 0.05, **{k: str(v).lower() for k, v in how.items()}}
        return (await self._do("POST", "/say", content=words, params=asked)).json()["utterance"]

    async def leave(self) -> None:
        await self._do("DELETE", "")


class Stand:
    """The stand-in venue's meeting `m`, from outside."""

    def __init__(self, venue: SpeechVenue, host: str) -> None:
        self.venue = venue
        self.address = f"ws://{host}/meetings/m"
        self.http = httpx.AsyncClient(base_url=f"http://{host}/meetings/m", timeout=20)

    def sitter(self, name: str) -> Sitter:
        return Sitter(self.http, name)

    @property
    def spoken(self) -> list[dict]:
        room = self.venue.rooms.get("m")
        return list(room.log) if room else []

    def went(self, speech: str) -> list[str]:
        return [s["state"] for s in self.spoken if s["speech"] == speech]


async def until(true: Callable[[], bool], within: float = 5) -> None:
    async with asyncio.timeout(within):
        # What is waited for happens on the thread of a server, which tells no event here.
        while not true():  # noqa: ASYNC110
            await asyncio.sleep(0.005)


@pytest.fixture
def smith():
    return FakeSmith()


@pytest.fixture
def service(smith):
    with Serving(smith.app()) as host:
        yield f"http://{host}"


@pytest.fixture
def venue(request):
    """`@pytest.mark.parametrize("venue", ["V-08"], indirect=True)` has it break a rule."""
    stand_in = SpeechVenue(VENUE_KEY, rate=200, broken=getattr(request, "param", None))
    with Serving(stand_in.app()) as host:
        yield Stand(stand_in, host)
