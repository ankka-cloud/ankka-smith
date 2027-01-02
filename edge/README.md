# The edge

A process that has the smith's seat in one meeting in a speech venue. It passes what the venue hears
to the smith's service, and what the smith says to the venue. It decides nothing but when to be
silent: it stops the smith's speech the moment a seat speaks or joins, without asking first.

It holds nothing. Kill it in the middle of a meeting and another takes the seat; nobody has to claim
theirs again. It listens on no port and writes no file, so it runs on a read-only file system.

## What it is never told

What an answer rests on, an answer given to its asker alone, a person's leave or token, or any words
from before it had the seat. It is told claim codes only as anybody in the meeting is: somebody says
one. It prints which meeting it has the seat of and how that ended, and never a word that was said.

## Running it

```bash
smith-edge                                                        # in this directory: uv run smith-edge
docker build -t smith-edge . && docker run --read-only --restart always --env-file edge.env smith-edge
just edges                                                        # two, beside a service on this machine
```

| Setting | What it is |
|---|---|
| `SMITH_URL` | where the smith's service is |
| `SMITH_VENUE_KEY` | the key the service admits a venue by |
| `SMITH_SPEECH_VENUES` | the venues it may join, comma-separated, as the service lists them |
| `SMITH_SPEECH_VENUE_KEY` | the key the venue admits the smith by. It is sent to no venue that is not listed |
| `SMITH_WAIT_FOR_SEAT` | how long the venue holds the smith's speech for a seat that is speaking, `5s` unless set |

An edge exits when its meeting is over, and **something must start it again**: it looks for the next
meeting as it starts. Run as many as there are to be meetings at once, and one more. The spare is
what takes over when one stops; with none, the meeting waits for one to be started, and ends after 5
minutes without.

It cannot be an ankka service. ankka hosts programs that serve HTTP, and calls one ready only while
it listens.

What it and the venue tell each other is
[the interface](../specs/002-meeting-in-speech/contracts/venue-interface.md), and what it calls on
the service is [here](../specs/002-meeting-in-speech/contracts/edge-http.md).
