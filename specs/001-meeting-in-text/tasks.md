# Tasks: A meeting held in text

**Input**: Design documents from `/specs/001-meeting-in-text/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: required. Every scenario in `features/` runs as a test through `GherkinSuite`, and each
story's suite is written before the code that passes it. A "break it" task changes the behaviour
once, watches the named scenario go red, and puts it back; nothing of it is committed.

**Organization**: by user story. Story 2 comes before story 1: an answer is read as the asker, and
there is no asker until a seat is claimed.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- Paths are from the repository's root. Scala sources are under `service/src/main/scala/smith/`
  and tests under `service/src/test/scala/smith/`, written here as `…/main/` and `…/test/`.

---

## Phase 1: Setup

- [X] T001 Create `service/` from ankka's template at `0.23.0`: `service/build.sbt` (Scala `3.9.0`, `ankka-sdk`, `ankka-runtime`, `ankka-http`, `ankka-agent`, `ankka-auth-oidc`, `ankka-telemetry-otlp`, `ankka-testkit`, `ankka-surface` `0.2.0`, munit; `Test / fork := true`, tests one at a time, `-Wunused:all`), `service/project/build.properties`, `service/project/plugins.sbt`, and `…/main/Main.scala` that starts with no component
- [X] T002 Write `service/service.json` with `"actsForPeople": true`, `runtime` `0.23.0`, and `SMITH_VENUE_KEY` and `ANTHROPIC_API_KEY` from project secrets
- [X] T003 [P] Create `stage/pyproject.toml` (`uv`, Python `3.13`, `httpx`, `starlette`, `uvicorn`, `pyyaml`; `ruff` and `pytest` for development; the script `smith-stage`) and an empty `stage/src/smith_stage/__init__.py`
- [X] T004 [P] Add the jobs `service` (`sbt -batch scalafmtCheckAll scalafmtSbtCheck test`, with `-Werror`, JDK 21, `uv` installed for the scene suite) and `stage` (`uv run ruff check`, `uv run pytest`) to `.github/workflows/ci.yml`, each filtered to its paths and `features/`
- [X] T005 [P] Add the recipes `service` and `stage` to `Justfile`, one command each, and make `check` stay the features alone
- [X] T006 [P] Read ankka's `build/local-projects.md` at `0.23.0` and create the layout `ankka local up` asks for under `local/`: `local/context-map.json`, `local/services/smith/service.json` and `local/local.json` naming the people "carol", "dev" and "eve"; write `service/README.md` saying how to run it on one machine

---

## Phase 2: Foundational

**Purpose**: what every story stands on. No story starts before this is done.

- [X] T007 Verify the seven items of research.md "Verify at implementation" in `…/test/VerifyFirstSuite.scala` against the test kit, and write what each found under "Found during implementation" in `specs/001-meeting-in-text/research.md`; stop and report if item 3 or 5 fails
- [X] T008 [P] Write `…/main/domain/Reading.scala`: `Reading`, `Asking`, `Basis`, their outcomes, as in data-model.md, with their codecs
- [X] T009 [P] Write `…/main/domain/Presence.scala`: intervals by subject, who is present at a moment, whether a seat is unidentified, with `…/test/domain/PresenceSuite.scala`
- [X] T010 Write `…/main/domain/Meeting.scala`: the state and events of data-model.md and the rules for `Invited`, `SeatJoined`, `SeatLeft`, `Ended`; no words in any event; with `…/test/domain/MeetingSuite.scala`
- [X] T011 Write `…/main/application/MeetingEntity.scala` over `Meeting.scala`, with serializers and manifests for every event and command
- [X] T012 [P] Write `…/main/application/UtteranceWords.scala` and `…/main/application/SaidWords.scala`, key value entities as in data-model.md
- [X] T013 [P] Write `…/main/application/MeetingRows.scala`: the views `UtteranceRows` and `SaidRows`
- [X] T014 Write `…/main/api/VenueEndpoint.scala` as in contracts/venue-http.md: admitted by `SMITH_VENUE_KEY` alone, seats joined and left, utterances kept (meta in the meeting, words in `UtteranceWords`), `said` as a numbered stream that takes `after`
- [X] T015 Write `…/main/api/MeetingsEndpoint.scala` with `Oidc.authenticate()`, `refusesActing`, and the routes `POST /meetings`, `GET /meetings/{id}` and `POST /meetings/{id}/end` of contracts/meetings-http.md
- [X] T016 Write `…/main/application/Readings.scala`, the port of contracts/readings.md, and `…/test/StandInInstallation.scala` that answers it from persons, projects, who may read which and `ScriptedService`s, refusing as the control plane does
- [X] T017 Write `…/test/SmithFixture.scala`: starts the whole service with `AnkkaTestKit`, `TestModelProvider`, the stand-in and a venue key; helpers to be a person (`asPerson`), to be the venue, to give a leave (`testKit.leaves`), and to read what the smith said
- [X] T018 Write `…/test/features/CommonSteps.scala`: the Background steps every feature shares (an installation with persons, a project with services, who may read, a meeting convened by a person, persons present, seats named)
- [X] T019 Register every component and both endpoints in `…/main/Main.scala`, and refuse to start with `SMITH_MODEL=scripted` when a model key is present

**Checkpoint**: a meeting can be invited to, seats join and speak, and what was said is kept.

---

## Phase 3: User Story 2 - Say who you are by claiming your seat (P1)

**Goal**: a person invites the smith, gives it leave, and proves a seat is theirs with a claim code.

**Independent Test**: three seats; one person claims and asks; a seat with the convener's name and
no claim is told how to claim, and nothing is read.

### Tests

- [X] T020 [P] [US2] Write `…/test/features/AttendingFeatures.scala`: `GherkinSuite("../features/meeting/attending.feature")` and its steps; watch all 7 fail
- [ ] T021 [P] [US2] Write `…/test/features/ClaimingFeatures.scala`: `GherkinSuite("../features/meeting/claiming.feature")` and its steps; watch all 11 fail

### Implementation

- [X] T022 [P] [US2] Write `…/main/domain/ClaimCode.scala`: 3 words of a 2,048-word list from a secure random source, its hash, its 5 minutes, with `…/test/domain/ClaimCodeSuite.scala`
- [X] T023 [US2] Add the claim rules to `…/main/domain/Meeting.scala`: `ClaimStarted`, `LeaveGiven`, `ClaimCodeGiven`, `ClaimProved`, `ClaimRefused`, `ClaimRanOut`; a code said from a seat is matched by hash before anything else and its words are never kept; earlier utterances of the seat take the subject; a returning seat is new
- [X] T024 [US2] Add `POST /meetings/{id}/claims` and `GET /meetings/{id}/claims/{claim}` to `…/main/api/MeetingsEndpoint.scala`: ask for the leave, compare the outcome's subject with the claim's, end a leave given by anyone else, give the claim code once
- [X] T025 [US2] Write `…/main/application/LeaveEnder.scala`: a consumer of the meeting's events that ends a person's leave when they are no longer present and every leave when the meeting ends, until it succeeds
- [X] T026 [US2] Make the smith say what it is on arriving, and tell a seat how a person claims one, in `…/main/api/VenueEndpoint.scala`, at most once a minute for a seat
- [X] T027 [US2] Enforce "only the convener ends a meeting", and that an utterance is the convener's only from a seat they have claimed, in `…/main/domain/Meeting.scala`
- [ ] T028 [US2] Run T020 and T021 green; then break it: take a leave given by a person other than the claim's, and keep the words of a claim code, each once, and watch `claiming.feature` go red

**Checkpoint**: people are present, by proof.

---

## Phase 4: User Story 1 - Ask and get an answer with its basis (P1) 🎯 MVP

**Goal**: a present person's question is answered from the systems, as them, with a recorded basis.

**Independent Test**: one person who may read "shop" asks which services run and how many orders
are late; the answers match and each basis lists exactly the readings made.

### Tests

- [ ] T029 [US1] Write `…/test/features/AnsweringFeatures.scala`: `GherkinSuite("../features/answering/answering.feature")` and its steps, scripting the model's tool calls with `TestModelProvider`; watch all 12 fail

### Implementation

- [X] T030 [P] [US1] Write `…/main/domain/Addressing.scala` with the whole-word match of `SMITH_NAME` only (the other ways come in story 4), with `…/test/domain/AddressingSuite.scala`
- [X] T031 [P] [US1] Write `…/main/application/AnswerEntity.scala` and the view `AnswerRows` in `…/main/application/MeetingRows.scala`
- [X] T032 [US1] Write `…/main/application/LeaveReadings.scala`: the port over `leaves.acting(leave)`, reading only the paths contracts/readings.md lists, taking a reading operation only from the service's document (`GET`, or `x-ankka-reads: true`), and turning `LeaveRefused` into "nothing can be read as this person"
- [X] T033 [US1] Write `…/main/application/SmithAgent.scala`: the five tools; each calls `Readings` with the asker's leave, writes the reading to `AnswerEntity`, then returns its result marked as content read from a system and cut at 16 KiB; `MemoryProvider.none`; a prompt that says the smith changes nothing and answers in a sentence or two
- [X] T034 [US1] Write `…/main/application/QuestionWorkflow.scala`: `gather` (the last 20 utterances the asker may read of the meeting, and the answers to them), `answer`, `give`; the limit of an answer as its timeout, ending the question as unanswered; "I do not know, and here is what I read" for an empty or unanswering basis; an asker who is no longer present stops the reading (FR-038)
- [X] T035 [US1] Start a `QuestionWorkflow` from `…/main/api/VenueEndpoint.scala` for an utterance of a present person that names the smith, one workflow and one agent session a question, so questions are worked on together (FR-039); record `QuestionAsked`, `AnswerGiven` and `QuestionUnanswered` in `…/main/domain/Meeting.scala`
- [X] T036 [US1] Give every answer to the asker alone for now, and say each reply through `SaidWords` with `replyTo`, naming its question and asker; add `GET /meetings/{id}/answers/mine` and `GET /meetings/{id}/answers/{answer}` to `…/main/api/MeetingsEndpoint.scala`
- [ ] T037 [US1] Run T029 green; then break it: let the model's reply add a reading to the basis, and make one reading with the service's own client, each once, and watch `answering.feature` go red

**Checkpoint**: the MVP. A claimed person is answered, privately, with a basis.

---

## Phase 5: User Story 3 - The meeting hears only what everyone in it may read (P2)

**Goal**: an answer reaches the meeting when everyone present may read it, or on the asker's yes;
a later arrival reads what came before on the convener's yes.

**Independent Test**: two people, one of whom may read a second project; the first project's
answer goes to the meeting, the second's to its asker, and to the meeting on the asker's yes.

### Tests

- [ ] T038 [P] [US3] Write `…/test/features/DisclosureFeatures.scala`: `GherkinSuite("../features/answering/disclosure.feature")`; watch all 13 fail
- [ ] T039 [P] [US3] Write `…/test/features/EarlierFeatures.scala`: `GherkinSuite("../features/answering/earlier.feature")`; watch all 7 fail

### Implementation

- [X] T040 [P] [US3] Write `…/main/domain/Disclosure.scala`: from who is present, whether a seat is unidentified, and the askings, decide `ToMeeting` or `ToAskerAlone` and who could not read; with `…/test/domain/DisclosureSuite.scala`
- [X] T041 [US3] Add the askings to `…/main/application/Readings.scala`, `…/main/application/LeaveReadings.scala` and `…/test/StandInInstallation.scala`: `readers` under the asker's leave, `HEAD` under the other person's own, `CannotSay` as contracts/readings.md says; keep each in `AnswerEntity`
- [X] T042 [US3] Add the step `disclose` to `…/main/application/QuestionWorkflow.scala`, taking who is present when the answer is given; give to the meeting or to the asker alone; tell the meeting only that it did, and which seat is unidentified and how to claim; tell the asker alone, through `GET /meetings/{id}/answers/mine`, who present may not read it and which seats are unidentified, and ask them whether to give it to the meeting, saying exactly what to say
- [X] T043 [US3] Add the smith's questions to `…/main/domain/Meeting.scala`: `YesAsked`, `YesSaid`, `NoSaid`, `AskLapsed`; a yes is the asked person's utterance from a claimed seat that names the smith and whose first other word is "yes"; one open question a person; a lapse at `SMITH_ASK_LIMIT`
- [X] T044 [US3] On the asker's yes, in `…/main/api/VenueEndpoint.scala` and `…/main/application/QuestionWorkflow.scala`: take who may not read again; where it differs from what the asker was told, tell them and ask again; otherwise give the answer to the meeting as `ToMeetingOnYes` with the yes
- [X] T045 [US3] Write `GET /meetings/{id}/record` in `…/main/api/MeetingsEndpoint.scala`: what was given to the meeting while the caller was present, from `UtteranceRows`, `AnswerRows` and `SaidRows`; never an answer given to the asker alone
- [X] T046 [US3] When a person becomes present after an answer was given to the meeting while they were not, tell the meeting and ask the convener (`ReadEarlier`); on the convener's yes record `EarlierOpened` and open the earlier part of the record to that person; where no answer was given while they were not present, ask nothing and open what was said then; in `…/main/domain/Meeting.scala` and `…/main/api/VenueEndpoint.scala`
- [X] T047 [US3] Limit the context of a question in `…/main/application/QuestionWorkflow.scala` to what its asker may read of the meeting: what they were present for, what the convener's yes opened, and their own answers; record in `AnswerEntity.followed` each answer given to the asker alone that was in the context, and give such an answer to the asker alone (FR-040)
- [ ] T048 [US3] Run T038 and T039 green; then break it: skip the askings, and accept a yes that does not name the smith, each once, and watch `disclosure.feature` go red

**Checkpoint**: nothing reaches the meeting that someone present may not read, without a yes.

---

## Phase 6: User Story 4 - The convener decides when the smith replies (P2)

**Goal**: the way of addressing decides which utterances the smith replies to.

**Independent Test**: a follow-up without the smith's name gets no reply under "by name" and a
reply after the convener sets "by name and follow-ups"; another person is refused.

- [ ] T049 [US4] Write `…/test/features/AddressingFeatures.scala`: `GherkinSuite("../features/meeting/addressing.feature")`, scripting the judge; watch all 6 fail
- [X] T050 [P] [US4] Finish `…/main/domain/Addressing.scala`: the three ways, a candidate follow-up (the next utterance of the person last replied to, within 60 seconds), and `lastReply` in `…/main/domain/Meeting.scala`
- [X] T051 [P] [US4] Write `…/main/application/AddressingJudge.scala`: an agent with no tool, given one utterance and the smith's last reply, that answers whether the smith is asked
- [X] T052 [US4] Add `PUT /meetings/{id}/addressing` and the `addressing` of an invitation to `…/main/api/MeetingsEndpoint.scala`, convener only; use the way of addressing in `…/main/api/VenueEndpoint.scala` before a question starts
- [ ] T053 [US4] Run T049 green; then break it: reply to every utterance once, and watch `addressing.feature` go red

---

## Phase 7: User Story 5 - A scene played by staged participants (P2)

**Goal**: the stage plays a written scene through a text venue and reports whether it passed.

**Independent Test**: a scene of two participants and six lines, played twice against a scripted
model, gives the same report; a false expectation fails it, naming the line.

### Tests

- [ ] T054 [P] [US5] Write `stage/tests/test_scene.py`: a scene file is parsed and checked as contracts/scene.md says, and each malformed one is refused with its reason
- [ ] T055 [US5] Write `…/test/SceneSuite.scala`: `GherkinSuite("../features/stage/scene.feature")` whose steps write a scene and a people file to a temporary directory, start `uv run --project ../stage smith-stage play` against the service the kit started, answer leaves through an address that calls `testKit.leaves.give`, and read the report; watch all 9 fail

### Implementation

- [ ] T056 [P] [US5] Write `stage/src/smith_stage/scene.py`: the scene and people files of contracts/scene.md, checked before anything is played
- [ ] T057 [P] [US5] Write `stage/src/smith_stage/venue.py`: the text venue, holding seats and giving each what the smith says to the meeting or to that seat from the moment it joined, over contracts/venue-http.md, reopening `said` with `after`
- [ ] T058 [P] [US5] Write `stage/src/smith_stage/person.py`: start a claim with a person's token, answer the leave's code as that person by `control-plane`, `local` or `kit`, read the claim code, read that person's own answers
- [ ] T059 [US5] Write `stage/src/smith_stage/play.py`: seat the participants, claim for those that play a person, say each line on its cue, hold each expectation, stop at the scene's limit naming a cue that did not happen
- [ ] T060 [US5] Write `stage/src/smith_stage/report.py` and `stage/src/smith_stage/cli.py`: the report of contracts/scene.md with replies under their lines, exit `0`, `1` or `2`, and the commands `venue`, `play`, `sit` and `claim`
- [ ] T061 [P] [US5] Write `stage/tests/test_play.py` against a fake smith in the test: cues in order, a reply to a named line, a cue that never happens, a seat that joins later and receives nothing said before it joined, and two playings whose reports differ only in `at`
- [ ] T062 [US5] Write `stage/scenes/two-people.yaml` (two participants, six lines), `stage/scenes/six-people.yaml` (six participants, 60 lines) and `stage/scenes/installation.yaml` (the 40 questions, 20 unclaimed seats, 10 later arrivals and the restart of quickstart part 3), with invented projects and people only
- [ ] T063 [US5] Run T054, T055 and T061 green; then break it: let the stage seat a participant as a person without a claim once, and watch `scene.feature` go red

---

## Phase 8: User Story 6 - The surface shows what is being talked about (P3)

**Goal**: the meeting's surface follows the answers given to the meeting, and only those.

**Independent Test**: ask about a project, then a service; the surface shows each. An answer to
the asker alone leaves it as it was.

- [ ] T064 [US6] Write `…/test/features/ShowingFeatures.scala`: `GherkinSuite("../features/showing/showing.feature")`; watch all 6 fail
- [X] T065 [US6] Write `…/main/application/MeetingSurface.scala`: the vocabulary of research R-12, opening a meeting's surface at "presence" on the invitation and a person's own on their first answer, and steering through the component client
- [X] T066 [US6] Register ankka-surface's components and mount `SurfaceEndpoint` admitting nobody in `…/main/Main.scala`; add the four surface routes of contracts/meetings-http.md to `…/main/api/MeetingsEndpoint.scala`
- [X] T067 [US6] Steer in the step `give` of `…/main/application/QuestionWorkflow.scala`: the meeting's surface for an answer given to the meeting, by what the answer is about; the asker's own, with the smith's open question as `pending`, for one given to them alone; back to "presence" when the meeting ends
- [ ] T068 [US6] Run T064 green; then break it: steer the meeting's surface for an answer given to the asker alone once, and watch `showing.feature` go red

---

## Phase 9: User Story 7 - A person takes back what they said (P3)

**Goal**: a person removes their own words; answers stay; the convener removes a whole meeting.

**Independent Test**: a person asks, is answered and takes back their words; the words are gone
from the record and the answer and its basis remain.

- [ ] T069 [US7] Write `…/test/features/WordsFeatures.scala`: `GherkinSuite("../features/meeting/words.feature")`; watch all 7 fail
- [X] T070 [US7] Add `POST /meetings/{id}/words/take-back` to `…/main/api/MeetingsEndpoint.scala`: set `words` to none in every `UtteranceWords` of the caller in that meeting; a yes keeps its `YesSaid`
- [X] T071 [US7] Add `DELETE /meetings/{id}` to `…/main/api/MeetingsEndpoint.scala`: for an ended meeting, delete every `UtteranceWords`, `SaidWords` and `AnswerEntity`, both surfaces' rows of it, then the meeting entity
- [ ] T072 [US7] Run T069 green; then break it: put an utterance's words in a `Heard` event once, and watch `words.feature` and `…/test/domain/MeetingSuite.scala` go red

---

## Phase 10: Polish

- [ ] T073 [P] Write `…/test/RestartSuite.scala`: restart the service in the middle of a meeting and of a question; no seat, claim, utterance or answer is lost, the question ends as unanswered and its asker is told, and the next question is answered (FR-004, SC-009)
- [ ] T074 [P] Write `…/test/CriteriaSuite.scala`: SC-005 (20 unclaimed seats with a person's name, nothing read), SC-006 (50 utterances that do not name the smith, no reply), SC-007 (taken-back words gone from the record within 5 seconds), SC-010 (10 later arrivals); and two edge cases: a person who arrives later while the convener is not present reads only what they are present for, and a yes said after the people present changed is answered with who may not read now and asked again
- [ ] T075 [P] Write `docs/limitations.md`: what was sent to a model cannot be taken back; only services that serve an OpenAPI document have reading operations; after an answer given to a person alone, their next answers stay with them alone until it is 20 utterances back or they say yes; an administrator who is not a member counts as unable to read; the scenarios run against a stand-in installation; a venue that stops without saying its seats left leaves them in the meeting, and their people's leaves standing until their bound
- [ ] T076 [P] Update `README.md` and `CLAUDE.md`: what is built, the commands `just service` and `just stage`, and any trap found, dated
- [ ] T077 Play `stage/scenes/six-people.yaml` ten times against a scripted model and record the time and that the reports agree (SC-008) under "Measurements" in `specs/001-meeting-in-text/research.md`
- [ ] T078 Run quickstart parts 1 and 2; write what part 3 needs of an installation, and that it was not run, in the pull request's "How it is tested"

---

## Dependencies

- Phase 1 → Phase 2 → every story.
- Story 2 (Phase 3) before story 1 (Phase 4): a question needs a present asker and a leave.
- Story 3 needs story 1. Story 4 needs story 1. Story 6 needs story 3. Story 7 needs story 3's
  record. Story 5 needs stories 1 to 4 for the scenes it plays; its Python parts (T054, T056 to
  T058, T061) need only the contracts.
- Within a story: its suite first, then domain, application, api, then green, then break it.

## Parallel examples

- Phase 1: T003, T004, T005, T006 together, after T001.
- Phase 2: T008, T009, T012, T013 together; T010 → T011 → T014, T015.
- Story 2: T020, T021 and T022 together.
- Story 5: T054, T056, T057 and T058 together, by someone who is not on the service.

## Implementation strategy

1. Phases 1 to 4 are the MVP: a claimed person is answered, with a basis, to them alone.
2. Story 3 lets the meeting hear. Story 4 makes the smith quiet. Stop and play
   `two-people.yaml` once story 5 is in.
3. Stories 6 and 7 complete the spec. Polish measures and writes the honest list.

## What is not done here

Quickstart part 3, the scene on an installation, is not run by the build: it needs an installation
and two people. T078 says so in the pull request. SC-001, SC-002, SC-003 and SC-004 are checked only
there; the build checks the rules behind them against the stand-in. No SDK page is written, so no language sample is
owed: the plan's "Languages reached" is none.
