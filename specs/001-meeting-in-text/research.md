# Research: a meeting held in text

What was read: ankka's `docs/` at `v0.23.0` (2026-12-25), and at `v0.22.0-10-ge97e5c1` the day
before; ankka-surface's `specs/001-surface/contracts/surface-http.md`, `DECISIONS.md` and README
at `v0.2.0`; ankka-brain's `conventions.md` and `voice.md` at `main`.

## Decided by the person

### R-01 A leave of the installation's, and nothing kept of a person's sign-in

- **Decision**: the smith reads as a person only under a leave that person gave it
  (`build/acting-for-a-person.md`). The design waited a day for ankka `0.23.0` to have one.
- **Why**: a leave is read only, bounded, named for the meeting, ended by either side, and names
  the smith beside the person in whatever answers it. Keeping a person's refresh token is their
  whole sign-in and names no actor.
- **Rejected**: the smith as a client of the installation's sign-in; the device grant.

### R-02 "Since when" is the platform's `since`

- **Decision**: the smith says `since` from `GET /services/{projectId}/{name}`. Where it is
  absent, it says the platform reports no time.
- **Rejected**: the time of the last change in the service's history, chosen while `0.22.0` had no
  `since`.

### R-03 Asking whether another person may read

- **Decision**: of the platform, `GET /projects/{projectId}/readers/{subject}` under the asker's
  leave. Of a service's operation, `HEAD` on its route under that other person's own leave: the
  platform runs the access rule and the handler and returns the status and no body.
- **Why**: both return nothing the reading holds. The person called the `HEAD` an asking.
- **Limits**: only a `GET` route answers `HEAD`. A reading operation of another method, and one
  whose description says it answers for its caller, cannot be asked about, and its answer goes to
  the asker alone. `readers` answers membership alone; a platform administrator who is not a
  member reads `false`, which sends the answer to the asker alone.
- **The list of projects** is the asker's own, and nobody can be asked about it whole. Since
  2026-12-26 each project on it is asked about: a real model lists them often, and every such answer
  stayed with its asker.

### R-04 The other answers of clarify

Under `## Clarifications` in the spec: a later arrival reads what came before on the convener's
yes; the asker's yes gives the meeting an answer; an asker who leaves stops the reading; the words
of a yes can be taken back and the yes stays; questions are worked on together.

## Decided here

### R-05 A claim asks for the leave, and the claim code follows it

- **Decision**: `POST /meetings/{id}/claims`, signed in, asks ankka for a leave with the meeting
  as its reference and answers the leave's code and address. When the claim is read again and the
  leave's outcome is `Given`, the smith compares `person.subject` with the claim's own subject, as
  the documentation requires; only then does it give the claim code. Any other person's leave
  under that code refuses the claim and is ended at once.
- **Why**: anyone shown a leave's code may answer it. The claim code goes the other way: from the
  smith to a signed-in person, and from that person's seat back to the smith. A seat that asked
  the smith for a code to show someone could be used to make that someone give leave to a seat
  that is not theirs.
- **Rejected**: one code for both, shown to a seat. The person takes two steps, give the leave and
  say the code, and the first is the installation's own page or `ankka leaves give`.

### R-06 The rules that start something are the entity's, not the model's

- **Decision**: a claim code is matched by its hash in `MeetingEntity`. A yes is an utterance from
  the person asked, that names the smith and whose first other word is "yes" (or "no"), while a
  question of the smith's to that person is open. The smith's question says exactly what to say.
  A person has one open question at a time; a second waits. A question lapses after 5 minutes as
  if answered no.
- **Why**: "speech is content". A model that decided what counts as a yes could be talked into
  one. The smith's name is a setting, `SMITH_NAME`, "smith" by default, matched as a whole word
  without regard to case.
- **Rejected**: the addressing judge deciding a yes.

### R-07 Whether the smith is asked

- **Decision**: "by name" is the same whole-word match. A follow-up is the next utterance of the
  person the smith last replied to, within 60 seconds, that `AddressingJudge` says goes on from
  that reply. "By judgement" asks `AddressingJudge` of every utterance from a present person.
  An utterance from an unidentified seat that names the smith is replied to with how to claim a
  seat, under every way of addressing, at most once a minute for a seat.
- **Why**: the judge decides only whether to reply. It is given the utterance and the smith's last
  reply, and no tool.

### R-08 A reading operation

- **Decision**: a reading operation is a route in the service's `GET /_ankka/openapi.json`,
  read under the asker's leave, whose method is `GET` or that carries `x-ankka-reads: true`.
  `x-ankka-answers-for-caller: true` sends its answer to the asker alone. A service with no
  document, or one the asker may not read, has no reading operations. The tool that reads refuses
  any other route before sending, and the platform refuses it again under a read-only leave.
- **Why**: FR-012. The document is the description the platform derives; only Scala, Java and
  Kotlin services serve one at `0.23.0`, and the limitations page says so.

### R-09 Words apart from events

- **Decision**: `MeetingEntity`'s events hold ids, seats, subjects, times, hashes and kinds.
  An utterance's words are `UtteranceWords`, a key value entity keyed by meeting and utterance;
  taking back updates it to a state with no words; removing the meeting deletes it. What the smith
  said is `SaidWords`; an answer, its basis and its askings are `AnswerEntity`. Removing a meeting
  deletes all three kinds and then the meeting entity.
- **Why**: `Personal[A]` erases by data subject and then refuses that subject's new writes, so a
  person who took back their words could not speak again in the meeting. A key value entity's
  value is replaced.
- **Left as it is**: what was sent to the model provider cannot be taken back. The agent runs with
  `MemoryProvider.none`, so nothing is kept in a session, and the limitations say the rest.

### R-10 One workflow and one agent session a question

- **Decision**: `QuestionWorkflow`, with the question as its id and the limit of an answer as its
  timeout (`SMITH_ANSWER_LIMIT`, 60 seconds). Its steps: gather what the asker may read of the
  meeting; run `SmithAgent` with that as context; decide how the answer is given; give it. The
  agent's session is the question's id.
- **Why**: an agent takes one request a session at a time, and FR-039 has questions worked on
  together. A restart ends the question as unanswered (see "Found during implementation").
- **The context** is the last 20 utterances the asker may read, and the answers to them: what
  was given to the meeting while they were present, what the convener's yes opened to them, and their own answers given to them alone.
  When an answer given to the asker alone was in it, the new answer goes to the asker alone too,
  whatever its own basis (FR-040): the model could repeat what it was shown.

### R-11 The tools write the basis

- **Decision**: `SmithAgent`'s tools are `projects`, `services_of(project)`,
  `service(project, name)`, `operations_of(project, service)` and
  `read(project, service, operation, parameters)`. Each calls the `Readings` port with the
  asker's leave, writes the reading to `AnswerEntity` with what was read, as whom, when and
  whether it failed, and only then returns to the model. What a tool returns is marked as content
  read from a system.
- **Why**: FR-014 and FR-015. The model cannot add to the basis or leave a reading out of it.
- **The model**: `AnthropicProvider.fromEnv()`, the model named by `SMITH_MODEL`,
  `claude-sonnet-5-6` unless set, for the 10 seconds of SC-001. With `SMITH_MODEL=scripted`,
  `Main` registers the scripted provider a test gives it, and refuses to start that way with a
  model key present.

### R-12 The surface, mounted closed

- **Decision**: ankka-surface's components are registered, and `SurfaceEndpoint` is mounted with
  an ACL that admits nobody. The smith steers through the component client. A meeting's surface
  has the meeting's id and the meeting as its owner; a person's own has `person/<subject>`. The
  vocabulary: shapes "presence", "estate", "service", "answer", home "presence"; anchors
  "project", "service", "answer". People read a surface through `MeetingsEndpoint`, which checks
  presence.
- **Why**: the library's endpoint takes one ACL for every route, and a person's move must be
  refused (FR-023). The library does not check that an owner is a person.
- **Verify**: `0.2.0` was built against ankka `0.21.0`.

### R-13 The text venue and the stage

- **Decision**: `stage/` is one Python program. `smith-stage venue` holds seats, sends what each
  says to `VenueEndpoint`, and gives each seat what the smith says to the meeting or to that seat,
  from the moment the seat joined and nothing before. `smith-stage play` plays a scene through a
  venue it starts. `smith-stage sit` is a person's seat at a terminal. A venue is admitted by a
  key, a project secret, `SMITH_VENUE_KEY`.
- **Why**: the spec has the stage supply the venue, and the contract is the one a later edge
  speaks. A venue is trusted to say which seat said what, as any venue is; it is trusted with
  nothing else, and never carries an answer given to the asker alone.
- **A staged person** has a token of that person's, from whoever runs the scene, and answers the
  leave's code as that person: with the control plane's `POST /leaves/answer/{code}/give`, with
  `ankka local leaves give`, or in a test with the kit's `leaves.give`, through an address the
  suite gives the stage.

### R-14 How the scenarios run, and what the kit cannot stand in for

- **Decision**: each feature file has a `GherkinSuite` in `service/src/test`, driving the whole
  service started by `AnkkaTestKit`: people by `testKit.asPerson`, leaves by `testKit.leaves`, the
  model by `TestModelProvider`, the services "orders" and "stock" by `ScriptedService`.
  `features/stage/scene.feature` is run by a suite that starts `smith-stage` as a process against
  that service.
- **The stand-in**: on one machine nothing answers a control plane read under a leave: the desk
  refuses it. So `Readings` has two implementations. `LeaveReadings` is the only one `Main` wires.
  The tests' `StandInInstallation` answers the same paths from what a scenario's Given says, keyed
  by the leave's person, and refuses as the control plane does. The scenarios therefore prove the
  smith's rules, and not that the platform holds them.
- **What covers the rest**: the scene `stage/scenes/installation.yaml`, played on an installation
  (quickstart, part 3), which checks SC-002 and SC-004 against `GET /leaves/{leaveId}/reads`.
- **Asked of ankka**: a control plane the test kit can script, added to `notes/ankka-requests.md`.

### R-15 Reading the meeting

- **Decision**: views over the key value entities, by meeting: utterances, answers and what the
  smith said. `GET /meetings/{id}/record` filters them by when the caller was present, and by the
  convener's yes. A taken-back utterance is a row with no words.
- **Verify**: that a view row follows an update of a key value entity to a wordless state within
  the 5 seconds of SC-007.

### R-16 Streams reconnect

The gateway ends a response at 15 seconds for an exposed service. Every stream the service serves
takes `after`, the number of the last thing received, and a client reopens it. A stream opened
under a leave ends with its token; the smith opens none.

### R-17 The build

`service/` follows ankka's template: sbt, `Test / fork := true`, tests one at a time, compile
free of warnings and `-Werror` in CI. `stage/` uses `uv`, `ruff` and `pytest`; the family's
conventions give no rule for Python. CI gains two jobs, each on its own paths.

## Verify at implementation

1. A `GET` to the control plane through `leaves.acting(leave).controlPlane` returns `since`, and
   `readers` answers a member of named projects as the documentation says.
2. `HEAD` under a leave on a `ScriptedService` and on a real route: `2xx` when admitted, `403`
   when not, no body.
3. ankka-surface `0.2.0` resolves and runs against ankka `0.23.0`; if not, build it with
   `-Dankka.version=0.23.0` and ask its repository for a release.
4. A view row follows a key value entity's update within 5 seconds, and its deletion.
5. `testKit.leaves.give(code, person)` produces `LeaveOutcome.Given` with that person's subject,
   and `asPerson` and a leave's person use the same subject.
6. `refusesActing` on `MeetingsEndpoint` refuses a service acting for a person with `403`.
7. `Oidc.authenticate()` admits the installation's issuer with the audience the console's tokens
   carry, so a person's own token from `ankka` is admitted by the smith.

## Found during implementation

The seven items to verify, 2026-12-25. Items 2 to 6 run in `VerifyFirstSuite`, which stays.

1. **Not run.** The test kit's desk refuses a control plane read, as R-14 expects, and the suite
   holds that. That `since` is in a service's status, and what `readers` answers, was read in
   ankka's `docs/reference/control-plane-api.md` at `v0.23.0`.
2. `HEAD` under a leave: `200` where a `ScriptedService` admits, `403` where it does not. On a real
   route, `200` and `403` with no body.
3. ankka-surface `0.2.0` runs on ankka `0.23.0`: a surface opens, moves, and its row follows. sbt
   refuses the version by itself, so `build.sbt` says it is meant.
4. A view's row followed a key value entity's update and its deletion, each within 5 seconds.
5. A given leave names the person by the subject `asPerson` signs them in with.
6. A route that refuses acting services answers one `403`.
7. **Not run.** The audience of a person's token at an installation is `ankka-controlplane`, read
   in the realm ankka's kustomization imports. `service.json` names it.

What differs from the design, and why:

- **A restart.** A workflow step that was running when the service stopped is run again only when
  something next calls the workflow, so a question open at a restart stayed open for good. `Waker`,
  a timer set before each question and each release starts, calls it every 5 seconds until it has
  ended. A question begun before the restart is then unanswered (SC-009, `RestartSuite`).
- **Consumers act on what the meeting decided.** `MeetingFollower` writes the smith's words and
  starts the workflows, `LeaveEnder` ends leaves, `SurfaceSteerer` moves the surface. Each may see
  an event twice and does the same thing both times.
- **How an answer was given is the meeting's**, in `Given`, and not the answer's. Whether it follows
  something private is judged when it is given: what counts is an answer given to its asker alone,
  and also one the meeting was given before somebody now present came, who has not been let read it.
  The second is stricter than FR-040 and follows from "Said aloud is said to everyone".
- **`DidNotWork`** is a reason of its own for a question that is unanswered. A model that refused
  was said to have given "no answer in time", which running the service by hand showed.
- **Projections are read every 300 ms**, and not every 3 s, which each reply waited for more than
  once.
- **A leave of a claim still open when the meeting ends** is looked at then and ended. One given
  after that stands until its own bound.
- **The scenes for an installation are three**: `installation.yaml` asks 40 questions,
  `arrivals.yaml` has 10 later arrivals and needs 11 people, and `unclaimed.yaml` has 20 seats
  nobody claimed, which in the same meeting would keep every answer with its asker.
- **A participant arrives late** when one of their lines is `{claim-code}`: they join and claim at
  that line. The report shows the line as the scene has it, never the code.
- **`smith-stage invite`** prints the id of a new meeting, which `sit` and `claim` need.

Decided by the person after the review, 2026-12-25, each a change to a contract:

- **Every reading is asked about**, the failed and the refused too, and not only the answered
  (`contracts/readings.md`, as FR-018 says).
- **A later arrival sees the meeting's surface at rest** until the convener's yes, or until it shows
  an answer they were present for (`contracts/meetings-http.md`).
- **An utterance has at most 4,000 characters**, and a claim code claims a seat only in one of at
  most 12 words. In a longer one its claim is refused and its words are not kept, decided after the
  second round, which found the code still good (`contracts/venue-http.md`).

## Design finished

2026-12-25: analyze reported nothing above LOW.

Corrected 2026-12-25, during the build: `/speckit-analyze` was run in full once. After its
remediations were applied, the second pass was mechanical cross-checks between the documents, and
no third full report was made. The line above rests on that.

## Measurements

2026-12-25, one machine (10 cores, 32 GB), a scripted model:

| What | Result |
|---|---|
| SC-008: `stage/scenes/six-people.yaml`, ten playings, five at a time | 19.3 s to 21.1 s each, against 180 s; ten reports the same but for their times |
| An answer about what is running, from the words to the venue, with no model to wait for | under 4 s, held by `CriteriaSuite`; SC-001 gives it 10 s with a model |

Repeat the first with `SMITH_PLAYINGS=10 sbt "testOnly smith.ScenesSuite"` in `service/`.
