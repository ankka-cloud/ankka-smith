# What the smith asks of its siblings

What later features of the smith need from ankka-forge and ankka-surface. Spec 001 needs none of
it: the smith only reads, and it alone steers a meeting's surface. Nothing here has been raised
with either repository yet. A feature here that depends on one of these is designed against that
repository's approved contract, never against its code.

## ankka-forge

Read at its `main` of 2026-12-20.

### Take a person's token, not only a browser's session
The core's `/api` needs a cookie session and a CSRF header, so only a person at its page can be a
builder. The smith acts as a person present, with that person's token naming the smith as the one
acting. **Asked**: `/api` admits a bearer token of a person who holds the builder role. This is
narrower than a builder seat for an agent: the smith is never a builder itself.

### Record who acted, and on what words
A change records who confirmed it. When a person confirms by saying yes in a meeting, the record
should say that the smith acted for them, and name the utterance. **Asked**: an actor and a
reference beside `confirmedBy`.

### A stream of a change's steps
The page polls a change every two seconds. The smith shows a build on the meeting's surface as it
happens. **Asked**: the steps of a change as a stream.

### An instance installed without hand steps
Installing an instance takes `kubectl` for two Secrets and several screens of the identity
provider. For the smith to start an instance during a meeting, every step must be a call made on a
person's authority. **Asked**: the core takes its credentials as project secrets, and the roles and
client it needs are made by a call. The identity provider's client is the hard part.

### How long a change takes
Not a request: a measurement owed before a demonstration is planned. The first instance built a
small application in 14 minutes, in TypeScript. The forge now writes Rust and has not been run on
an installation.

### Limits that shape what the smith proposes
Not requests. An instance builds one service, with no interface, that calls no other system, in an
organization of its own. What the smith proposes to a meeting must fit that, and the smith is how
the new system is asked beside the old ones.

## ankka-surface

Read at `v0.2.0`.

### A surface that a meeting holds and several people steer
Its decision 0001 says a surface has one person and that a second person steering it is not
designed. A meeting's surface is steered by the smith and, once people confirm by a tap, by each
person present, each move kept with who made it. **Asked**: a surface held by something other than
one person, with more than one steerer. **Needed by**: the feature with spoken and tapped
confirmation. Spec 001 uses the surface as released, the smith its only steerer.

### Nothing else, as far as is known
The shapes, what they are about and the device classes for the smith's video and a shared screen
are this repository's vocabulary, which ankka-surface leaves to its consumer. The focus lane is
there for the surface to follow what the smith is speaking about.
