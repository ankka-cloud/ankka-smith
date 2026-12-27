# Contract: the stage's stand-in speech venue

`smith-stage speech-venue`. It keeps `venue-interface.md` towards the smith and carries no sound:
what a seat says is given to it as words, as if it had heard them. It is for scenes, for the
scenarios, and for a person at a terminal. It shows nothing about how well a real venue hears.

A meeting's address is `ws://<host>/meetings/<meeting>`.

## Seats

| Route | Does |
|---|---|
| `GET /meetings/{m}/sit?name=` | a seat, for as long as this stream is read: server-sent events, first `{seat, key}`, then everything that seat hears: `{from, words}` for another seat's speech, `{from: "the smith", speech, words, marked, state, characters}` for the smith's |
| `POST /meetings/{m}/seats/{seat}/say` (`Authorization: Bearer <key>`; body: the words) | the seat says it. `?for=2.0`: how many seconds the speech lasts (default: by its length). `?part=0.5`: only that part of the words is heard. `?unclear=true`: it cannot be made out. `?unnamed=true`: the venue cannot say whose it was. Answers `202` when the speech has ended |
| `DELETE /meetings/{m}/seats/{seat}` | the seat leaves |
| `PUT /meetings/{m}/seats/{seat}/echo` | from now on the venue hears the smith's speech from this seat too, and tells it as that seat's `heard`: a venue that breaks V-06, for the scenario that the smith guards against it |

## The venue's own switches

| Route | Does |
|---|---|
| `PUT /meetings/{m}/door` `{"open": false}` | `join` is `refused`, `not-admitted`, until opened |
| `POST /meetings/{m}/remove-smith` | `removed` |
| `POST /meetings/{m}/restart` | every stream ends and every seat is given a new id, as a venue that was restarted |
| `GET /meetings/{m}/spoken?after=` | server-sent events of every `speak` it was given and how each went: what the stage holds `expect.spoke` against |

## Speaking

It speaks at `--rate` characters a second (15; the tests use 200), so a speech takes time and can
be stopped part way. It keeps V-07 to V-12 by its own clock.

## Breaking a rule on purpose

`--break V-08` starts a venue that keeps every rule but that one, for SC-004: `check-venue` must
fail that check and no other.

## check-venue

`smith-stage check-venue --address <a meeting's address> --key <key> --seats <address of the seat routes above>`

Runs one check for each rule V-01 to V-17 and reports each as kept or broken; exits `0` when all
are kept. To put seats in the venue and have them speak it uses the seat routes above; a venue
that is not the stand-in supplies those routes for its own tests.
