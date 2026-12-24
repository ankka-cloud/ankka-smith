# Research: a meeting held in text

Read on 2026-12-24, before the plan. The plan is not written: R-01 stops it. This file keeps what
was found so that the plan starts from it when the design resumes
(`/speckit-design --from plan`). Entries marked *proposed* are this file's leaning, not a decision;
the plan confirms or replaces each.

What was read: ankka's `docs/` at `v0.22.0-10-ge97e5c1` (10 commits past `v0.22.0`);
ankka-surface's `specs/001-surface/contracts/surface-http.md` and `DECISIONS.md` at `v0.2.0`;
ankka-brain's `conventions.md` and `voice.md` at `main`.

## Decided by the person

### R-01 Reading as a person waits for ankka

- **Decision**: nothing that reads as a person is built until ankka can give a service a token for
  a person that names the service as the one acting. The request is
  `notes/ankka-requests/acting-for-a-person.md`.
- **Why**: at `0.22.0` the only ways are forwarding a 5-minute access token or keeping the
  person's own refresh token, which is their whole sign-in and names no actor.
- **Rejected**: the smith as a client of the installation's sign-in, keeping a refresh token per
  person per meeting; the device grant to the same end.

### R-02 "Since when" is the time of the last change

- **Decision**: the smith reads `GET /services/{projectId}/{name}/history` and says when the
  service was last changed. It never says "running since".
- **Why**: status carries `lifecycle`, `generation`, `readyInstances`, `desiredInstances`,
  `detail`, `confirmed`, `paused`, `suspended`, and no time.

## Found, and what it means for the plan

### R-03 Who may read a project

A person's role is per organization, `owner` or `member`; every member reads every project of the
organization, its logs and history included. `platform-admin` reads everything. A non-member is
answered `404`, and membership is checked on every request. "May read the project" in the features
is membership of the project's organization. Two projects one person may read and another may not
are in two organizations.

### R-04 What the platform reports

`GET /organizations`, `GET /projects?organization=`, `GET /services/{projectId}`,
`GET /services/{projectId}/{name}` and its `/history`, with a person's bearer token. History holds
the last 50 changes and their actor. Descriptors are readable by members and hold literal variable
values, so the smith does not read `/descriptor`. `GET /auth/whoami` claims pending invitations
for the caller, so the smith never calls it. The documented address is `https://api.<base
domain>`; whether a deployed service may use the in-cluster address is not documented.

### R-05 Reading operations (*proposed*)

No mark says a route only reads. A route's description carries a summary and tags, and the
document is served at `GET /_ankka/openapi.json` when the service opts in with `withOpenApi(acl)`
(Scala, Java and Kotlin only). Proposed: a reading operation is a `GET` route tagged `reading`; one
tagged `reading-for-its-reader` answers for its caller. Anything else is not used. A service in
another SDK cannot say either at `0.22.0`.

### R-06 Whether another person may read (*proposed*)

No route answers it. Proposed: for what the platform reports, read
`GET /organizations/{organizationId}/members` as the asker and look for each person present; for a
reading operation, take the admission its description records: open, or a bearer token, means
every signed-in person may; `x-ankka-admission: not-open` means the smith cannot tell. Where it
cannot tell, the answer goes to the asker alone (FR-037). Whether a `member` may read the members
list is to be verified.

### R-07 Words that can be taken back (*proposed*)

`Personal[A]` erases by data subject, destroys a key and removes no bytes, and refuses new
personal writes for that subject afterwards: a person who took back their words could not speak
again. A key value entity's `deleteEntity()` replaces the value with the empty state. Proposed: the
meeting's events hold an utterance's seat, person and time; its words are in a key value entity of
their own, emptied when taken back. An agent session keeps what it was sent, so the agent runs
with `MemoryProvider.none` and is given the kept words each time. What was sent to a model
provider is out of reach, and the limitations page says so.

### R-08 The surface (*proposed*)

ankka-surface is a library: `cloud.ankka:ankka-surface_3`, mounted in the consumer's own service,
with a `Vocabulary` the consumer declares. It was built against ankka `0.21.0`. `owner` is a
string the library does not check, so a meeting can hold one. The mounted endpoint takes one ACL
for every route. Proposed: mount it closed to everything but the service itself, so a person's
move is refused, and serve a meeting's surface and a person's own through the smith's routes. An
exposed service's response, a stream included, is ended by the gateway at 15 seconds; a renderer
reconnects.

### R-09 The agent and its tests (*proposed*)

`Agent` with `FunctionTool`s, at most three parameters each; one request per session at a time, so
each question has a session of its own (FR-039). `TestModelProvider` scripts a model's replies and
tool calls and fails when the script runs out. `GherkinSuite("features")` runs the feature files as
munit tests. `AnkkaTestKit` starts the whole service on Docker Postgres; `ScriptedService` stands
in for another service. The test kit has no signed-in person (asked in R-01's request).

### R-10 The text venue (*proposed*)

The spec has the stage supply it. Proposed: a small program in `stage/` that holds seats, relays
what each says to the service over the contract a later edge will use, and delivers what the smith
says to the meeting. An answer to the asker alone never passes through it.

### R-11 What counts as a yes (*proposed*)

Deciding that an utterance is a yes is not given to the model. Proposed: a yes is an utterance
from the person asked, that names the smith and whose first other word is "yes", while a question
of the smith's to that person is open; the question says exactly what to say.

### R-12 The build

Scala `3.9.0`, JDK 21, sbt, munit, `"cloud.ankka" %% "ankka-sdk"`, `ankka-runtime`, `ankka-http`,
`ankka-agent`, `ankka-auth-oidc`, `ankka-testkit`, from `https://maven.ankka.cloud`. Tests are
serialised and need Docker. The conventions give no tooling for Python or TypeScript.

## Verify when the design resumes

- The released shape of a leave and its token, against `notes/ankka-requests/acting-for-a-person.md`.
- Whether ankka-surface has a release built against the ankka release the smith pins.
- Whether a `member` reads `GET /organizations/{organizationId}/members`.
- What a route under `Authenticate` answers to another project's service presenting a person's
  token.
