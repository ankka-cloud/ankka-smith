"""smith-edge: waits for a meeting that wants the smith, has its seat there, and exits when it ends.

It takes no arguments and writes no file. Run as many as there are to be meetings at once, and one
more to take over from one that stops; whatever runs them starts another when one exits.
"""

import argparse
import asyncio
import contextlib
import os
import random
import signal
import sys
import uuid
from collections.abc import Mapping
from dataclasses import dataclass, field

import httpx

from smith_edge.passing import End, hold
from smith_edge.service import Service, Wanted

TRIES_AGAIN_AFTER = 2.0
"""How long after a venue gave no seat a meeting is asked for again, in seconds."""


class NotSet(Exception):
    """A setting is missing or cannot be read."""


@dataclass(frozen=True)
class Settings:
    service: str
    service_key: str = field(repr=False)
    venues: tuple[str, ...]
    venue_key: str = field(repr=False)
    wait: float

    def lists(self, address: str) -> bool:
        """Whether an address is in a venue the operator listed: no other is sent the key."""
        return any(address.startswith(f"{v}/") for v in self.venues) and ".." not in address


def settings(env: Mapping[str, str]) -> Settings:
    def need(name: str) -> str:
        if not (value := env.get(name, "").strip()):
            raise NotSet(f"{name} is not set")
        return value

    venues = [v.strip().rstrip("/") for v in need("SMITH_SPEECH_VENUES").split(",")]
    try:
        wait = float(env.get("SMITH_WAIT_FOR_SEAT", "5s").removesuffix("s"))
    except ValueError as e:
        raise NotSet("SMITH_WAIT_FOR_SEAT is not a number of seconds") from e
    if not 0 <= wait <= 600:
        raise NotSet("SMITH_WAIT_FOR_SEAT is not between 0 and 600 seconds")
    return Settings(
        need("SMITH_URL"),
        need("SMITH_VENUE_KEY"),
        tuple(v for v in venues if v),
        need("SMITH_SPEECH_VENUE_KEY"),
        wait,
    )


def main(argv: list[str] | None = None) -> None:
    argparse.ArgumentParser(prog="smith-edge", description=__doc__).parse_args(argv)
    try:
        end = asyncio.run(run(settings(os.environ)))
    except (NotSet, httpx.HTTPError) as e:
        print(f"smith-edge: {e}", file=sys.stderr)
        sys.exit(2)
    print(f"smith-edge: {end.value}", file=sys.stderr)


async def run(known: Settings) -> End:
    """One meeting, from finding it to its end."""
    stop = asyncio.Event()
    loop = asyncio.get_running_loop()
    for signalled in (signal.SIGTERM, signal.SIGINT):
        loop.add_signal_handler(signalled, stop.set)
    async with Service(known.service, known.service_key, f"e-{uuid.uuid4()}") as service:
        while not stop.is_set():
            found = await _unless(stop, _taken(service, known))
            if not found:
                continue
            end = await hold(service, *found, known.venue_key, known.wait, stop)
            if end is not End.REFUSED:
                return end
            await _unless(stop, asyncio.sleep(TRIES_AGAIN_AFTER))
        return End.STOPPED


async def _taken(service: Service, known: Settings) -> tuple[Wanted, int] | None:
    """A meeting this edge was given the seat of, if there was one."""
    wanted = [w for w in await service.wanted() if known.lists(w.address)]
    # In no order, so that one meeting whose venue gives no seat holds up no other.
    for meeting in random.sample(wanted, len(wanted)):
        after = await service.take(meeting.meeting)
        if after is not None:
            return meeting, after
    # Another edge was first, or none is in a venue known here: wanted answers at once then.
    await asyncio.sleep(random.uniform(0.2, 0.6))
    return None


async def _unless(stop: asyncio.Event, work):
    """What work comes to, or nothing when the edge is told to stop first."""
    doing, stopping = asyncio.ensure_future(work), asyncio.create_task(stop.wait())
    await asyncio.wait([doing, stopping], return_when=asyncio.FIRST_COMPLETED)
    for task in (doing, stopping):
        if not task.done():
            task.cancel()
            with contextlib.suppress(asyncio.CancelledError):
                await task
    return None if doing.cancelled() else doing.result()
