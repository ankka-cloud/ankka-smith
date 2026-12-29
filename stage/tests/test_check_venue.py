import asyncio

import pytest
from running import Serving

from smith_stage import check_venue
from smith_stage.check_venue import Checks
from smith_stage.speech_venue import RULES, SpeechVenue


@pytest.fixture(autouse=True)
def soon(monkeypatch):
    """What the stand-in does it does at once, so what it does not is seen as soon."""
    monkeypatch.setattr(check_venue, "SETTLES", 0.3)


def checked(broken=None):
    with Serving(SpeechVenue("a-key", rate=200, broken=broken).app()) as host:

        async def every():
            checks = Checks(f"ws://{host}/meetings/c1", "a-key", f"http://{host}")
            return {kept.rule: kept.broken async for kept in checks.every()}

        return asyncio.run(every())


def test_the_stand_in_keeps_every_rule():
    assert checked() == dict.fromkeys(RULES)


@pytest.mark.parametrize("rule", RULES)
def test_a_venue_that_breaks_one_rule_fails_that_check_and_no_other(rule):
    """SC-004."""
    assert [r for r, broken in checked(rule).items() if broken] == [rule], checked(rule)
