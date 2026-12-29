"""The smith's service as an edge sees it, from a script. What the service decides is played by the
service's own suites; this one gives the seat to one edge, and keeps what it is told, in order."""

import asyncio
import json
from typing import Any

from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import JSONResponse, Response, StreamingResponse
from starlette.routing import Route

KEY = "a-venue-key"
AT = "2026-01-01T09:00:00Z"


class FakeSmith:
    def __init__(self) -> None:
        self.meetings: dict[str, str] = {}
        self.holder: str | None = None
        self.held_before = False
        self.after = 0
        self.said: list[dict[str, Any]] = []
        self.told: list[tuple[str, Any]] = []
        self.asked_after: list[int] = []
        self.renewed = 0
        self.away = False
        self.drops_said = False
        self.withholds: set[int] = set()
        self.slow_to_seat = 0.0

    takes_no_utterance = False

    def says(self, words: str, kind: str = "arrival", to: Any = "meeting") -> str:
        number = len(self.said) + 1
        speech = f"m-1/{number}"
        self.said.append(
            {
                "number": number,
                "to": to,
                "kind": kind,
                "words": words,
                "marked": f"<speak>{words}</speak>",
                "speech": speech,
                "at": AT,
            }
        )
        return speech

    def of(self, kind: str) -> list[Any]:
        return [body for told, body in self.told if told == kind]

    def app(self) -> Starlette:
        def route(path: str, call, *methods: str) -> Route:
            async def checked(request: Request) -> Response:
                if request.headers.get("authorization") != f"Bearer {KEY}":
                    return JSONResponse({}, 403)
                if self.away:
                    return JSONResponse({}, 503)
                return await call(request)

            return Route(f"/venue{path}", checked, methods=list(methods))

        at = "/meetings/{id}"
        return Starlette(
            routes=[
                route("/wanted", self._wanted, "GET"),
                route(f"{at}/edge", self._take, "POST"),
                route(at + "/edge/{edge}", self._hold, "PUT", "DELETE"),
                route(at + "/edge/{edge}/refused", self._refused, "POST"),
                route(f"{at}/seats", self._seats, "PUT"),
                route(at + "/seats/{seat}", self._seat, "PUT", "DELETE"),
                route(f"{at}/utterances", self._heard, "POST"),
                route(f"{at}/said", self._said, "GET"),
                route(at + "/said/{number}/spoken", self._spoken, "PUT"),
            ]
        )

    async def _wanted(self, request: Request) -> Response:
        for _ in range(int(request.query_params["wait"]) * 20):
            if self.meetings and not self.holder:
                break
            await asyncio.sleep(0.05)
        free = {} if self.holder else self.meetings
        return JSONResponse(
            [
                {"meeting": m, "address": a, "name": "The smith", "since": AT}
                for m, a in free.items()
            ]
        )

    async def _take(self, request: Request) -> Response:
        edge = (await request.json())["edge"]
        if self.holder not in (None, edge) or request.path_params["id"] not in self.meetings:
            return JSONResponse({}, 409)
        self.holder, before, self.held_before = edge, self.held_before, True
        self.told.append(("take", edge))
        return JSONResponse({"until": AT, "after": self.after, "returning": before})

    async def _hold(self, request: Request) -> Response:
        if request.path_params["edge"] != self.holder:
            return JSONResponse({}, 409)
        if request.method == "DELETE":
            why = request.query_params["why"]
            self.told.append(("gave-up", why))
            self.holder = None
            if why != "stopping":
                self.meetings.clear()
            return Response(status_code=204)
        self.renewed += 1
        return JSONResponse({"until": AT})

    async def _refused(self, request: Request) -> Response:
        self.told.append(("refused", (await request.json())["why"]))
        self.holder = None
        return Response(status_code=204)

    async def _seats(self, request: Request) -> Response:
        self.told.append(("seats", await request.json()))
        return Response(status_code=204)

    async def _seat(self, request: Request) -> Response:
        seat = request.path_params["seat"]
        if request.method == "DELETE":
            self.told.append(("left", seat))
            return Response(status_code=204)
        await asyncio.sleep(self.slow_to_seat)
        self.told.append(("joined", {"seat": seat, **await request.json()}))
        # Whoever comes keeps an answer that was not said to its end from the meeting.
        done = {n for n, b in self.of("spoken") if b["state"] == "finished"}
        answers = {s["number"] for s in self.said if s["kind"] == "answer"}
        self.withholds |= answers - done
        return Response(status_code=204)

    async def _heard(self, request: Request) -> Response:
        self.told.append(("heard", await request.json()))
        if self.takes_no_utterance:
            return JSONResponse({"error": "no"}, 400)
        return JSONResponse({}, 202)

    async def _spoken(self, request: Request) -> Response:
        self.told.append(("spoken", (int(request.path_params["number"]), await request.json())))
        return Response(status_code=204)

    async def _said(self, request: Request) -> Response:
        after = int(request.query_params["after"])
        self.asked_after.append(after)

        async def events():
            sent = after
            while not await request.is_disconnected():
                for said in self.said[sent:]:
                    sent += 1
                    if said["number"] in self.withholds:
                        continue
                    yield f"event: said\ndata: {json.dumps(said)}\n\n"
                    if self.drops_said:
                        self.drops_said = False
                        return
                await asyncio.sleep(0.01)

        return StreamingResponse(events(), media_type="text/event-stream")
