# What the smith asks of its siblings

What later features of the smith need from ankka-forge and ankka-surface. Spec 001 needs none of it:
the smith only reads, and it alone steers a meeting's surface. Both repositories answered on
2026-12-26; each entry is kept as it was asked, with its answer under it. A feature here that
depends on one of these is designed against that repository's approved contract, never against its
code.

## ankka-forge

Asked of its `main` of 2026-12-20. Answered by its spec 003, on `main` at `48b1650` and in no release
yet. What the smith is designed against is
`specs/003-acting-for-a-person/contracts/core-api.md` there, which differs from what was asked.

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
nothing is built on a person's own sign-in kept by the smith. The feature that drives ankka-forge
cannot be designed until one of these gives way:

- the person signs in to a client of the smith's own when they confirm, and the smith uses that
  token until it expires, about 5 minutes, and keeps none: enough to confirm, and not to follow a
  change of up to 45 minutes;
- the same, with the sign-in kept for as long as the change runs, which reverses that decision;
- a leave of ankka's that allows more than reading, which the core also admits: asked of both.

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
