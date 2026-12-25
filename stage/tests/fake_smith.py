"""A smith that answers from a script, over the contracts the stage speaks. It is not the smith:
what the smith does with a scene is played by the service's own suite."""

import asyncio
import json
import threading
import time
from collections.abc import Callable
from typing import Any

import uvicorn
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import JSONResponse, Response, StreamingResponse
from starlette.routing import Route

KEY = "a-venue-key"


class FakeSmith:
    """`answers` maps words to (given, text, basis, seconds) and is matched on what is said."""

    def __init__(self) -> None:
        self.answers: dict[str, tuple[str, str, list[str], float]] = {}
        self.shapes: dict[str, dict[str, Any]] = {}
        self.said: list[dict[str, Any]] = []
        self.heard: list[tuple[str, str, float]] = []
        self.kept: list[dict[str, Any]] = []
        self.seats: dict[str, str] = {}
        self.subjects: dict[str, str] = {}
        self.claims: dict[str, dict[str, Any]] = {}
        self.surface: dict[str, Any] = {"shape": "presence"}
        self.drops_after: int | None = None
        self.ended = False
        self.asked_after: list[int] = []
        self._work: set[asyncio.Task[None]] = set()

    def tell(self, kind: str, words: str, to: Any = "meeting", reply_to: str | None = None) -> None:
        said = {"number": len(self.said) + 1, "to": to, "kind": kind, "words": words, "at": "now"}
        self.said.append(said | ({"replyTo": reply_to} if reply_to else {}))

    def app(self) -> Starlette:
        def person(call: Callable) -> Callable:
            async def checked(request: Request) -> Response:
                who = request.headers.get("authorization", "").removeprefix("Bearer token-of-")
                if not who or who.startswith("Bearer"):
                    return JSONResponse({}, 401)
                return await call(request, who)

            return checked

        def venue(call: Callable) -> Callable:
            async def checked(request: Request) -> Response:
                if request.headers.get("authorization") != f"Bearer {KEY}":
                    return JSONResponse({}, 403)
                return await call(request)

            return checked

        async def invite(request: Request, who: str) -> Response:
            self.tell("arrival", "I am the smith.")
            return JSONResponse({"id": "m-1", "convener": who}, 201)

        async def start(request: Request, who: str) -> Response:
            id = f"c-{len(self.claims) + 1}"
            self.claims[id] = {"who": who, "state": "leave-asked", "code": f"alpha beta {id}"}
            return JSONResponse({"claim": id, "leaveCode": f"L-{id}"}, 201)

        async def give(request: Request) -> Response:
            claim = self.claims[request.query_params["code"].removeprefix("L-")]
            claim["given_by"] = request.query_params["as"]
            return Response(status_code=204)

        async def claim(request: Request, who: str) -> Response:
            claim = self.claims[request.path_params["claim"]]
            if claim["state"] == "leave-asked" and claim.get("given_by") == who:
                claim["state"] = "code-given"
                return JSONResponse({"state": "code-given", "claimCode": claim["code"]})
            return JSONResponse({"state": claim["state"]})

        async def join(request: Request) -> Response:
            seat = request.path_params["seat"]
            if request.method == "PUT":
                self.seats[seat] = (await request.json())["name"]
            else:
                self.seats.pop(seat, None)
            return Response(status_code=204)

        async def utter(request: Request) -> Response:
            body = await request.json()
            name = self.seats[body["seat"]]
            self.heard.append((name, body["words"], time.monotonic()))
            for proved in self.claims.values():
                if proved["code"] in body["words"]:
                    proved["state"] = "proved"
                    self.subjects[body["seat"]] = proved["who"]
                    return JSONResponse({}, 202)
            for words, answer in self.answers.items():
                if words in body["words"]:
                    work = asyncio.create_task(self._reply(body, *answer))
                    self._work.add(work)
                    work.add_done_callback(self._work.discard)
            return JSONResponse({}, 202)

        async def said(request: Request) -> Response:
            after = int(request.query_params["after"])
            self.asked_after.append(after)

            async def events():
                sent = after
                while not await request.is_disconnected():
                    for s in self.said[sent:]:
                        yield f"event: said\ndata: {json.dumps(s)}\n\n"
                        sent += 1
                        if self.drops_after == sent:
                            self.drops_after = None
                            return
                    await asyncio.sleep(0.02)

            return StreamingResponse(events(), media_type="text/event-stream")

        async def mine(request: Request, who: str) -> Response:
            alone = [
                a for a in self.kept if a["asker"] == who and a["given"] == "to-the-asker-alone"
            ]
            return JSONResponse({"answers": alone})

        async def record(request: Request, who: str) -> Response:
            given = [a for a in self.kept if a["given"] != "to-the-asker-alone"]
            return JSONResponse({"entries": [{"kind": "answer", "answer": a} for a in given]})

        async def surface(request: Request, who: str) -> Response:
            return JSONResponse(self.surface)

        async def end(request: Request, who: str) -> Response:
            self.ended = True
            return Response(status_code=204)

        at = "/meetings/{id}"
        return Starlette(
            routes=[
                Route("/meetings", person(invite), methods=["POST"]),
                Route(f"{at}/claims", person(start), methods=["POST"]),
                Route(at + "/claims/{claim}", person(claim)),
                Route(f"{at}/answers/mine", person(mine)),
                Route(f"{at}/record", person(record)),
                Route(f"{at}/surface", person(surface)),
                Route(f"{at}/end", person(end), methods=["POST"]),
                Route("/give", give, methods=["POST"]),
                Route(f"/venue{at}" + "/seats/{seat}", venue(join), methods=["PUT", "DELETE"]),
                Route(f"/venue{at}/utterances", venue(utter), methods=["POST"]),
                Route(f"/venue{at}/said", venue(said)),
            ]
        )

    async def _reply(
        self, body: dict[str, Any], given: str, text: str, basis: list[str], takes: float
    ) -> None:
        await asyncio.sleep(takes)
        utterance = body["utterance"]
        read = [{"what": b} for b in basis]
        asker = self.subjects.get(body["seat"], "")
        if given == "how-to-claim":
            self.tell("how-to-claim", text, {"seat": body["seat"]}, utterance)
            return
        self.kept.append(
            {"question": utterance, "asker": asker, "given": given, "text": text, "basis": read}
        )
        if given == "to-the-asker-alone":
            self.tell("alone-notice", "I gave somebody an answer.", reply_to=utterance)
        else:
            self.tell("answer", text, reply_to=utterance)
            self.surface = self.shapes.get(text, self.surface)


class Running:
    """The fake smith at an address of its own, for as long as a test needs it."""

    def __init__(self, smith: FakeSmith) -> None:
        settings = uvicorn.Config(
            smith.app(), port=0, log_level="error", timeout_graceful_shutdown=1
        )
        self._server = uvicorn.Server(settings)
        self._thread = threading.Thread(target=self._server.run, daemon=True)

    def __enter__(self) -> str:
        self._thread.start()
        while not self._server.started:
            time.sleep(0.01)
        port = self._server.servers[0].sockets[0].getsockname()[1]
        return f"http://127.0.0.1:{port}"

    def __exit__(self, *_: object) -> None:
        self._server.should_exit = True
        self._thread.join(5)
