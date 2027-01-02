# What the smith asks of its siblings

What later features of the smith need from ankka-forge, ankka-surface and a speech venue. Spec 001 needs none of it:
the smith only reads, and it alone steers a meeting's surface. Both repositories answered on
2026-12-26; each entry is kept as it was asked, with its answer under it. A feature here that
depends on one of these is designed against that repository's approved contract, never against its
code.

## ankka-forge

Asked of its `main` of 2026-12-20. Answered by its spec 003, which `v0.2.0` releases. What the smith
is designed against is `specs/003-acting-for-a-person/contracts/core-api.md` there, which differs
from what was asked.

### Take a person's token, not only a browser's session
The core's `/api` needs a cookie session and a CSRF header, so only a person at its page can be a
builder. The smith acts as a person present, with that person's token naming the smith as the one
acting. **Asked**: `/api` admits a bearer token of a person who holds the builder role. This is
narrower than a builder seat for an agent: the smith is never a builder itself.

**Answered**: yes, for a token of the instance's identity provider with the core's client in `aud`, the
builder role in `realm_access.roles`, and in `azp` a client the instance lists in `FORGE_ACTORS`. How
the smith comes by one is left to the smith.

**Open: the smith has no such token.** A token under a leave of ankka's is signed by the control
plane, allows reading only and carries no roles, so the core refuses it. Spec 001 decided that
nothing is built on a person's own sign-in kept by the smith, and that stands (decided 2026-12-26):
the smith waits for a leave that allows changes at services it names, which the core also admits.
**Asked** of ankka in [ankka-requests/changing-for-a-person.md](ankka-requests/changing-for-a-person.md),
and of ankka-forge in
[ankka-forge-requests/a-builder-under-a-leave.md](ankka-forge-requests/a-builder-under-a-leave.md).
Both can be designed at once; ankka's is released first. The feature that drives ankka-forge waits
for both.

### Record who acted, and on what words
A change records who confirmed it. When a person confirms by saying yes in a meeting, the record
should say that the smith acted for them, and name the utterance. **Asked**: an actor and a
reference beside `confirmedBy`.

**Answered**: `acting: {actor, reference}` beside every name in a record. The actor is the token's
`azp`, never what the caller says. Confirming through an actor needs a reference of at most 500
characters. It should name the meeting and the utterance, never the words: they could not be taken
back from there.

### A stream of a change's steps
The page polls a change every two seconds. The smith shows a build on the meeting's surface as it
happens. **Asked**: the steps of a change as a stream.

**Answered**: `GET /api/changes/{id}/steps?after=<n>`, server-sent events named `stage`, `step`,
`outcome` and `heartbeat`. It ends when the token that opened it expires, and is followed again with
the last step's number and a new token.

### An instance installed without hand steps
Installing an instance takes `kubectl` for two Secrets and several screens of the identity
provider. For the smith to start an instance during a meeting, every step must be a call made on a
person's authority. **Asked**: the core takes its credentials as project secrets, and the roles and
client it needs are made by a call. The identity provider's client is the hard part.

**Not answered**: left out of its spec 003, and its limitations still say that credentials reach the
cluster by `kubectl`. A meeting can change an instance that is there; it cannot start one.

### How long a change takes
Not a request: a measurement owed before a demonstration is planned. The first instance built a
small application in 14 minutes, in TypeScript. The forge now writes Rust and has not been run on
an installation.

### Limits that shape what the smith proposes
Not requests. An instance builds one service, with no interface, that calls no other system, in an
organization of its own. What the smith proposes to a meeting must fit that, and the smith is how
the new system is asked beside the old ones.

## ankka-surface

Asked of `v0.2.0`. Answered by its spec 003, which `v0.3.0` releases. The contract is
`specs/001-surface/contracts/surface-http.md` there.

### A surface that a meeting holds and several people steer
Its decision 0001 says a surface has one person and that a second person steering it is not
designed. A meeting's surface is steered by the smith and, once people confirm by a tap, by each
person present, each move kept with who made it. **Asked**: a surface held by something other than
one person, with more than one steerer. **Needed by**: the feature with spoken and tapped
confirmation. Spec 001 uses the surface as released, the smith its only steerer.

**Answered**: an owner may be a group, and a move, a say, a hear and a showing may each name a
`steerer`, kept on the rail and as `movedBy`. It is a name and nothing is compared with it: who may
steer, and that a caller is the steerer they name, are the smith's to check in front of the surface.
Moves apply in the order they arrive, and none can be made to depend on the version its steerer saw.
So a tap that confirms must name the question it answers, and not only the surface.

### Nothing else, as far as is known
The shapes, what they are about and the device classes for the smith's video and a shared screen
are this repository's vocabulary, which ankka-surface leaves to its consumer. The focus lane is
there for the surface to follow what the smith is speaking about.

## The family's speech venue

**Answered** by [ankka-meet](https://github.com/ankka-cloud/ankka-meet), whose `v0.1.0` (2027-01-02)
keeps the interface and runs `check-venue` in its CI at this repository's commit `8f56b00`. It hears
with Deepgram and speaks with ElevenLabs, on LiveKit behind a port of its own. The smith took a seat
in it on 2027-01-02 with no sound; with sound is not yet tried.

**Open: a word for "could not speak".** The interface has none, so ankka-meet ends the smith's
stream with status 1011 and the smith loses its seat. A word for it is the two projects' to agree.

**Open: no video.** The interface carries none; the smith's video needs a part agreed with
ankka-meet.

As it was asked: there was no such project. The person decided on 2026-12-27 that the family has a conferencing
system of its own, rather than the smith joining a meeting product: those give a participant that is
not a person no way in that lets the smith work as it must. Spec 002 is the smith's side of it.

### Keep the interface
**Asked**: everything in
[venue-interface.md](../specs/002-meeting-in-speech/contracts/venue-interface.md), the 17 rules V-01
to V-17 among them. The venue hears and speaks, tells the smith who is there and what each seat
said, and speaks the smith's words by their marks. It gives the smith no sound. The rules that keep
what is private private are V-09, a seat that joins stops the smith, and V-14, a smith whose stream
ended says nothing more.

**How to check it**: `smith-stage check-venue --address <a meeting> --key <its key> --seats <routes>`
says of each rule whether it is kept, and exits `0` only when all are. It says words from seats, so
the venue needs the routes for seats of
[stand-in-venue.md](../specs/002-meeting-in-speech/contracts/stand-in-venue.md) while it is checked.
The stage's stand-in, `smith-stage speech-venue`, passes it and is there to read.

### Hearing and speaking
The person's first choice is Deepgram for hearing and ElevenLabs for speaking (2026-12-27). Nothing
here depends on either.

### Say what becomes of the sound
The smith says that it keeps the words it hears. That a meeting's sound goes to those who hear and
speak for the venue is the venue's to say to the people in it.
