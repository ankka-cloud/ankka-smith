"""The text venue as a server, for people who sit in a meeting at a terminal."""

import asyncio
import contextlib
import json
import secrets
from collections.abc import AsyncIterator

import httpx
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import JSONResponse, Response, StreamingResponse
from starlette.routing import Route

from smith_stage.venue import Venue

STILL_HERE = 15.0
"""How often a seat's stream says something, so that a seat that is gone is seen, in seconds."""


def application(smith: str, key: str) -> Starlette:
    venues: dict[str, Venue] = {}
    joining = asyncio.Lock()

    async def venue(meeting: str) -> Venue:
        async with joining:
            if meeting not in venues:
                venues[meeting] = await Venue(smith, key, meeting).__aenter__()
            return venues[meeting]

    async def sit(request: Request) -> Response:
        """A seat, for as long as this stream is read. It ends with the connection."""
        here = await venue(request.path_params["meeting"])
        try:
            seat = await here.join(request.query_params.get("name", "Somebody"))
        except httpx.HTTPStatusError as e:
            return JSONResponse({"error": "the smith refused"}, e.response.status_code)

        async def events() -> AsyncIterator[str]:
            try:
                yield f"data: {json.dumps({'seat': seat.id, 'key': seat.key})}\n\n"
                while True:
                    try:
                        heard = await asyncio.wait_for(seat.inbox.get(), STILL_HERE)
                    except TimeoutError:
                        yield ": still here\n\n"
                        continue
                    said = {"speaker": heard.speaker, "words": heard.words}
                    yield f"data: {json.dumps(said)}\n\n"
            finally:
                with contextlib.suppress(httpx.HTTPError):
                    await asyncio.shield(here.leave(seat))

        return StreamingResponse(events(), media_type="text/event-stream")

    async def say(request: Request) -> Response:
        here = venues.get(request.path_params["meeting"])
        seat = here.seats.get(request.path_params["seat"]) if here else None
        if not here or not seat:
            return JSONResponse({"error": "this seat is not in the meeting"}, 404)
        sent = request.headers.get("authorization", "")
        if not secrets.compare_digest(sent.encode(), f"Bearer {seat.key}".encode()):
            return JSONResponse({"error": "only the seat itself speaks from it"}, 403)
        try:
            await here.say(seat, (await request.body()).decode())
        except httpx.HTTPStatusError as e:
            return JSONResponse({"error": "the smith refused"}, e.response.status_code)
        return Response(status_code=202)

    @contextlib.asynccontextmanager
    async def lifespan(_: Starlette) -> AsyncIterator[None]:
        yield
        for here in venues.values():
            await here.__aexit__(None, None, None)

    return Starlette(
        routes=[
            Route("/meetings/{meeting}/sit", sit),
            Route("/meetings/{meeting}/seats/{seat}/say", say, methods=["POST"]),
        ],
        lifespan=lifespan,
    )
