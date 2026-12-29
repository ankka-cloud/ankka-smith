"""A person, by a token of their own: everything here is what they could do themselves."""

import asyncio
from typing import Any
from urllib.parse import quote

import httpx

from smith_stage.scene import People, Person


class Refused(Exception):
    """A person was refused, and by what."""


class Acting:
    """One person at the smith, and at whatever answers their leave."""

    def __init__(self, person: Person, people: People) -> None:
        self.person = person
        self._people = people
        self._http = httpx.AsyncClient(
            base_url=people.smith,
            headers={"authorization": f"Bearer {person.token}"},
            timeout=10,
        )

    async def __aenter__(self) -> "Acting":
        return self

    async def __aexit__(self, *_: object) -> None:
        await self._http.aclose()

    async def _ask(self, method: str, path: str, body: Any = None) -> dict[str, Any]:
        answer = await self._http.request(method, path, json=body)
        if answer.is_error:
            raise Refused(f"{self.person.name}: {method} {path}: {answer.status_code}")
        return answer.json() if answer.content else {}

    async def invite(self, addressing: str | None = None, at: str | None = None) -> str:
        """To a meeting in the text venue, or in the speech venue it has an address in."""
        way = {"addressing": addressing} if addressing else {}
        venue = {"venue": "speech", "at": at} if at else {"venue": "text"}
        return (await self._ask("POST", "/meetings", {**venue, **way}))["id"]

    async def meeting(self, meeting: str) -> dict[str, Any]:
        return await self._ask("GET", f"/meetings/{meeting}")

    async def end(self, meeting: str) -> None:
        await self._ask("POST", f"/meetings/{meeting}/end")

    async def start_claim(self, meeting: str) -> dict[str, Any]:
        return await self._ask("POST", f"/meetings/{meeting}/claims")

    async def claim_code(self, meeting: str, claim: str, within: float = 30) -> str:
        """Waits for the leave to be given. The code is in one answer, and in none after it."""
        async with asyncio.timeout(within):
            while True:
                seen = await self._ask("GET", f"/meetings/{meeting}/claims/{claim}")
                if code := seen.get("claimCode"):
                    return code
                if seen["state"] != "leave-asked":
                    raise Refused(f"the claim of {self.person.name} is {seen['state']}")
                await asyncio.sleep(0.2)

    async def proved(self, meeting: str, claim: str, within: float = 10) -> None:
        async with asyncio.timeout(within):
            while True:
                seen = await self._ask("GET", f"/meetings/{meeting}/claims/{claim}")
                if seen["state"] == "proved":
                    return
                if seen["state"] != "code-given":
                    raise Refused(f"the claim of {self.person.name} is {seen['state']}")
                await asyncio.sleep(0.1)

    async def give_leave(self, code: str) -> None:
        """Answers the leave's code as this person, the way the people file says they do."""
        match self.person.leave:
            case "control-plane":
                path = f"{self._people.control_plane}/leaves/answer/{quote(code, safe='')}/give"
                answer = await self._http.post(path)
            case "kit":
                asked = {"code": code, "as": self.person.name}
                answer = await self._http.post(f"{self._people.kit}/give", params=asked)
            case _:
                command = ("ankka", "local", "leaves", "give", "--as", self.person.name, code)
                process = await asyncio.create_subprocess_exec(*command)
                if await process.wait():
                    raise Refused(f"{self.person.name} could not give the leave {code}")
                return
        if answer.is_error:
            raise Refused(f"{self.person.name} could not give the leave: {answer.status_code}")

    async def claim(self, meeting: str) -> tuple[str, str]:
        """A claim with its leave given: its id, and the code to say from the seat."""
        started = await self.start_claim(meeting)
        await self.give_leave(started["leaveCode"])
        return started["claim"], await self.claim_code(meeting, started["claim"])

    async def surface(self, meeting: str) -> dict[str, Any]:
        return await self._ask("GET", f"/meetings/{meeting}/surface")

    async def answers(self, meeting: str) -> list[dict[str, Any]]:
        """Every answer this person may read: those given to them alone, and the meeting's."""
        alone = await self._ask("GET", f"/meetings/{meeting}/answers/mine")
        record = await self._ask("GET", f"/meetings/{meeting}/record")
        return alone["answers"] + [e["answer"] for e in record["entries"] if e.get("answer")]
