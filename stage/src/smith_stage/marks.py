"""The marks of a reply, as a venue reads them."""

import re

ALLOWED = {
    "speak": re.compile(r""),
    "emphasis": re.compile(r' level="(reduced|moderate|strong)"'),
    "say-as": re.compile(r' interpret-as="(characters|cardinal|ordinal|date|time)"'),
    "sub": re.compile(r' alias="[^"<>]*"'),
}
PAUSE = re.compile(r'<break time="(\d+)ms"/>')
MARK = re.compile(r"<(/?)([a-z-]+)([^<>]*)>")
LONGEST = 2000
"""A pause is at most this long, in milliseconds."""


class NotMarks(Exception):
    """What is marked holds something that is no mark of the interface."""


def plain(marked: str) -> str:
    """The words with every mark taken away. Raises when it is not marked as the interface says."""
    words: list[str] = []
    within: list[str] = []
    at = 0
    while at < len(marked):
        if at and not within:
            raise NotMarks("something follows the whole")
        if marked[at] != "<":
            until = marked.find("<", at)
            until = len(marked) if until < 0 else until
            if not within:
                raise NotMarks("something is outside the whole")
            words.append(_text(marked[at:until]))
            at = until
        elif pause := PAUSE.match(marked, at):
            if not within or int(pause[1]) > LONGEST:
                raise NotMarks(f"{pause[0]} is not a pause here")
            at = pause.end()
        else:
            mark = MARK.match(marked, at)
            if not mark or mark[2] not in ALLOWED:
                raise NotMarks(f"{marked[at : at + 20]!r} is not a mark")
            closes, name, given = mark.groups()
            if closes:
                if given or not within or within.pop() != name:
                    raise NotMarks(f"</{name}> closes nothing")
            else:
                if (name == "speak") == bool(within) or not ALLOWED[name].fullmatch(given):
                    raise NotMarks(f"{mark[0]} is not a mark here")
                within.append(name)
            at = mark.end()
    if within or not marked:
        raise NotMarks("it is not whole")
    return "".join(words)


def _text(escaped: str) -> str:
    if ">" in escaped or re.search(r"&(?!(amp|lt|gt);)", escaped):
        raise NotMarks("a character is not written as text is")
    return escaped.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")


def are_of(marked: str, words: str) -> bool:
    try:
        return plain(marked) == words
    except NotMarks:
        return False
