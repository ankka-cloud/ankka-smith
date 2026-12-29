# Tasks: A meeting held in speech

**Input**: Design documents from `/specs/002-meeting-in-speech/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: required. Every scenario in `features/` runs as a test through `GherkinSuite`; the 46
this feature adds run against the service, the stage's stand-in venue and two edges
(`SpeechFixture`), and each story's steps are written before the code that passes them. A "break
it" task changes the behaviour once, watches the named scenario go red, and puts it back; nothing
of it is committed.

**Organization**: by user story. Story 2 comes before story 1, as in spec 001: an answer is read as
the asker, and there is no asker until a seat is claimed.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- Paths are from the repository's root. Scala sources are under `service/src/main/scala/smith/`
  and tests under `service/src/test/scala/smith/`, written here as `…/main/` and `…/test/`.
- "the interface" is `specs/002-meeting-in-speech/contracts/venue-interface.md`; the other
  contracts are named by their file in `specs/002-meeting-in-speech/contracts/`.

---

## Phase 1: Setup

- [X] T001 Create `edge/pyproject.toml` (`uv`, Python `3.13`, `httpx`, `websockets`; `ruff`, `pytest` and `pytest-asyncio` for development; the script `smith-edge`; the same ruff rules as `stage/pyproject.toml`), `edge/.python-version` and an empty `edge/src/smith_edge/__init__.py`
- [X] T002 [P] Add `websockets` to `stage/pyproject.toml` and lock it in `stage/uv.lock`
- [X] T003 [P] Add the recipe `edge` (`cd edge && uv run ruff check && uv run pytest`) to `Justfile`, and the job `edge` to `.github/workflows/ci.yml` filtered to `edge/**`; add `edge/**` and `stage/**` to the paths of the job `service`, which now starts both
- [X] T004 [P] Add the settings of data-model.md "Settings" that the service reads (`SMITH_EDGE_LIMIT`, `SMITH_EDGE_HOLD`, `SMITH_READING_AFTER`, `SMITH_HEARD_AS`, `SMITH_SPEECH_VENUES`) to `…/main/application/Wiring.scala` with their defaults, to `service/service.json` and `local/services/smith/service.json` inside `service.env`, and to `…/test/SettingsSuite.scala`; run `ankka local up` once to see the descriptors are taken (trap of 2026-12-25)

---

## Phase 2: Foundational

**Purpose**: a meeting in a speech venue exists, an edge holds its seat, and words pass both ways.
No story starts before this is done.

- [X] T005 Verify items 1, 2, 4, 5 and 6 of research.md "Verify at implementation" in `…/test/VerifyFirstSuite.scala` (item 3 is T043's); write what each found under "Found during implementation" in `specs/002-meeting-in-speech/research.md`; where item 1 or 2 fails, take the fallback research.md names and say so there
- [X] T006 [P] Write `…/main/domain/Plain.scala`: words made plain (lower case, punctuation dropped, numerals as words, the smith's name by `SMITH_HEARD_AS`), with `…/test/domain/PlainSuite.scala`
- [X] T007 [P] Write `…/main/domain/Marks.scala`: `mark(words, names)` and `plain(marked)` as data-model.md "Marks" and the interface's "Marks", escaping first; with `…/test/domain/MarksSuite.scala` holding `plain(mark(w, n)) == w` for generated words, among them words that hold `<break/>`, `&` and `</speak>`
- [X] T008 Add to `…/main/domain/Meeting.scala` the state, events and rules of data-model.md for `venue`, `edge`, `away`, `cannotSit`, `voucher` and the reasons of `Ended`: invite to a speech venue, edge takes the seat, edge lost, edge refused, removed by the venue, seats reported; no words in any event; with cases in `…/test/domain/MeetingSuite.scala` for each rule
- [X] T009 Add the commands and events of T008 to `…/main/application/MeetingEntity.scala` with serializers and manifests, keeping every stored event of spec 001 readable (a test in `…/test/RestartSuite.scala` replays a journal written before this change)
- [X] T010 [P] Write `…/main/application/EdgeHold.scala`: the key value entity of data-model.md "EdgeHold", renewed, refused to any edge but the holder
- [X] T011 Write `…/main/application/EdgeWatch.scala`: the timers `EdgeWatch` and `EdgeLimit` of data-model.md "Timers", and have `…/main/application/Waker.scala` call them after a restart
- [X] T012 Add to `…/main/api/VenueEndpoint.scala` the routes of edge-http.md "Finding and holding a meeting" and "Seats" (`wanted`, the edge's take, renew, give up and refused, `PUT …/seats`), and to `said` the fields `marked` and `speech`; add `marked` to `SaidWords` in `…/main/application/Words.scala`, filled by `Marks.mark` wherever `…/main/application/Sayings.scala` says something; refuse a body that is not JSON with `415`
- [X] T013 Add to `…/main/api/MeetingsEndpoint.scala` the invitation `{venue: "speech", at}` refused outside `SMITH_SPEECH_VENUES`, and `venue`, `edge`, `cannotSit` and `ended.why` on `GET /meetings/{id}`, as meetings-http.md
- [X] T014 [P] Write `stage/src/smith_stage/frames.py`: every frame of the interface as a checked type, reading and writing JSON, refusing an unknown `type` or field; with `stage/tests/test_frames.py`
- [X] T015 Write `stage/src/smith_stage/speech_venue.py` and the command `speech-venue` in `stage/src/smith_stage/cli.py`: the stand-in venue of stand-in-venue.md keeping rules V-01 to V-17 by its own clock, its seat routes (`sit`, `say` with `for`, `part`, `unclear`, `unnamed`, leave, `echo`), its switches (`door`, `remove-smith`, `restart`, `spoken`), `--rate` and `--break <rule>`; with `stage/tests/test_speech_venue.py` for each rule
- [X] T016 [P] Write `edge/src/smith_edge/venue.py`: the edge's own reading of the interface's frames and the stream (join, hello or refused, the frames in, `speak`, `stop`, `leave`, close `1003` on a binary frame, silent for 30 seconds is ended); with `edge/tests/test_venue.py` against the stand-in venue of T015
- [X] T017 [P] Write `edge/src/smith_edge/service.py`: edge-http.md as calls (`wanted` with its wait, the take, renewing every 2 seconds, giving up, refused, seats, utterances, the `said` stream reopened from the last number, `spoken`), each sent again while the service is away; with `edge/tests/fake_smith.py` and `edge/tests/test_service.py`
- [X] T018 Write `edge/src/smith_edge/passing.py` and `edge/src/smith_edge/cli.py`: `smith-edge` waits for a wanted meeting, takes its seat in the service, joins the venue, reports the seats of `hello` with their vouchers, passes `seat.joined`, `seat.left` and `heard` to the service and every saying to the meeting above `after` to the venue as `speak`, passes `spoken` back, sends `stop` on `speech.began` or `seat.joined` while a speech is unfinished, gives the seat up with the right `why`, and exits when the meeting ends or the hold is another's; it writes no file and keeps nothing between frames; with `edge/tests/test_passing.py`
- [X] T019 Write `…/test/SpeechFixture.scala` over `SmithFixture`: starts `smith-stage speech-venue` (rate 200) and two `smith-edge` processes against the service the kit started, each edge in an empty directory of its own; helpers to invite to a meeting in the venue, to sit, to say (whole, in part, unclear, unnamed, for some seconds, at once), to read what the venue was given to speak, to kill the edge that holds the seat, and to list what is in each edge's directory
- [X] T020 Add to `…/test/features/CommonSteps.scala` the steps the new scenarios share: "a meeting in a speech venue the smith attends, convened by …", "the meeting is in a speech venue", "the edge is away", "the edge returns", "… is spoken to the meeting", "… is not spoken"; every one acts through `SpeechFixture` and none calls `VenueEndpoint` in the edge's place
- [ ] T021 Run `just service` and `just stage`: every scenario of spec 001 still passes (trap of 2026-12-25: the fixture signs everyone in)

**Checkpoint**: invited to a speech venue, the smith takes a seat through an edge; what a seat says
arrives as an utterance, and what the smith says to the meeting is given to the venue to speak.

---

## Phase 3: User Story 2 - Claim your seat by speaking the claim code (P1)

**Goal**: a claim code heard whole from a seat proves the claim; anything less claims nothing; a
yes is heard whole or is not a yes.

**Independent Test**: three seats in a speech venue; one person's code is heard and they are
answered; half a code leaves a seat unidentified; a used code claims nothing from another seat.

- [X] T022 [US2] Add steps to `…/test/features/ClaimingFeatures.scala` for the three scenarios this feature adds to `features/meeting/claiming.feature` and to `…/test/features/DisclosureFeatures.scala` for "a yes heard in part gives the meeting nothing"; see them fail
- [X] T023 [US2] In `…/main/domain/Meeting.scala` and `…/main/domain/ClaimCode.scala`, match a claim code and a yes on `Plain` words, whole and never by likeness (data-model.md "Heard", rule 3), keeping the 12-word limit; cases in `…/test/domain/ClaimCodeSuite.scala` for a code with punctuation, capitals and a numeral, and for a code with one word wrong or missing
- [X] T024 [P] [US2] Remove from `service/src/main/resources/claim-words.txt` every word that sounds like another in it or like a number, keep 2,048 words or make the code four words in `…/main/domain/ClaimCode.scala` so that it keeps at least 33 bits, and list what was removed and why under "Found during implementation" in `specs/002-meeting-in-speech/research.md` (R-11)
- [X] T025 [US2] Say `Claimed` to the meeting when a claim is proved in a speech venue, in `…/main/application/Sayings.scala` and `…/main/application/MeetingFollower.scala`: whose words the seat's now are (FR-010); say `how-to-claim` to the meeting in a speech venue and nothing else that was for one seat (R-12)
- [ ] T026 [US2] Break it once: match a claim code on any two of its three words; watch "a claim code heard in part claims nothing" go red; put it back

**Checkpoint**: a person in a speech venue is present after speaking their code.

---

## Phase 4: User Story 1 - Ask in speech and hear the answer (P1)

**Goal**: a question heard is answered as in text, and an answer given to the meeting is given to
the venue to speak, marked; an answer for the asker alone is not.

**Independent Test**: one person present asks which services are running; the venue is given an
answer that matches the systems; the utterance holds the words heard; the words given to the venue
without their marks are the answer kept.

- [X] T027 [P] [US1] Add steps to `…/test/features/AttendingFeatures.scala` for the six scenarios this feature adds to `features/meeting/attending.feature`; see them fail
- [X] T028 [P] [US1] Write `…/test/features/HearingFeatures.scala` for the six scenarios of `features/speech/hearing.feature`; see them fail
- [X] T029 [P] [US1] Write `…/test/features/SpeakingFeatures.scala` with the steps for the six scenarios of `features/speech/speaking.feature` that belong to this story (spoken, not spoken, the basis, reading, marks, what a system gives); see them fail
- [X] T030 [US1] Say the arrival of a speech venue in `…/main/application/Sayings.scala`: what the text arrival says, that the smith keeps the words it hears and how a person takes theirs back (FR-003), in sentences short enough to be spoken
- [X] T031 [US1] End the meeting with `RemovedByVenue` when the edge gives the seat up with `removed`, keep `cannotSit` when it reports `refused`, and end it with `NoEdge` when `EdgeLimit` fires with no edge having taken the seat, in `…/main/application/MeetingEntity.scala` and `…/main/application/EdgeWatch.scala` (FR-002, FR-004); the edge leaves the venue when the service says the meeting ended (`edge/src/smith_edge/passing.py`)
- [X] T032 [US1] In `…/main/api/VenueEndpoint.scala` and `…/main/domain/Meeting.scala`, keep an utterance with `unclear` as kind `Unclear` with no words, no reply and no question (FR-009), and one from the seat `unnamed` under the reserved seat that is never claimed and is not a seat in the meeting (FR-005); add `Unclear` to `UtteranceWords` in `…/main/application/Words.scala` and to the record in `…/main/application/Library.scala`
- [X] T033 [P] [US1] Write `…/main/domain/Echo.scala` (R-10: the plain words heard are a run of at least 3 words of the saying being spoken or ended less than 2 seconds ago, or all of it) with `…/test/domain/EchoSuite.scala`, and call it in `…/main/api/VenueEndpoint.scala` before `Act.Hear`, keeping nothing when it holds (FR-008)
- [X] T034 [US1] Add the route `PUT …/said/{number}/spoken` of edge-http.md to `…/main/api/VenueEndpoint.scala`, the events `SpeakingBegan` and `SpeakingEnded` and the state `speaking` to `…/main/domain/Meeting.scala`, and `spoken` to `SaidWords`
- [X] T035 [US1] Give `Marks.mark` the names of an answer's basis (projects, services, operations) where `…/main/application/QuestionWorkflow.scala` and `…/main/application/ReleaseWorkflow.scala` say an answer, so the model's text is escaped and never read for marks (FR-034)
- [X] T036 [US1] Add the timer `ReadingNotice` to `…/main/application/EdgeWatch.scala`, set when a question is asked in a speech venue, saying `Reading` once if the question is still `Asked` (FR-015, R-13); `Waker` calls it
- [ ] T037 [US1] Break it once, each put back: (a) pass an answer given to the asker alone to the edge: "an answer given to the asker alone is not spoken" goes red; (b) let `Marks.mark` pass `<break/>` from a reading through unescaped: "what a system gives is spoken as words and never as marks" goes red; (c) skip `Echo`: "what the smith says is never heard as a seat's utterance" goes red

**Checkpoint**: a meeting can be held in speech from arrival to answer.

---

## Phase 5: User Story 3 - The edge is stopped and started and the meeting goes on (P1)

**Goal**: an edge is killed mid-meeting, another takes the seat by itself, nobody claims again,
and what was unfinished is given again with who may hear it decided then.

**Independent Test**: two people present; the edge is killed while the venue speaks an answer; both
are still present; the smith says it heard nothing in between and the answer is spoken again;
nothing of the meeting is where the killed edge ran.

- [X] T038 [US3] Write `…/test/features/EdgeFeatures.scala` for the twelve scenarios of `features/speech/edge.feature`; "the edge holds nothing of the meeting" kills the edge with `SIGKILL` and lists its directory; see them fail
- [X] T039 [US3] Add to `…/main/domain/Meeting.scala` the rule "Seats reported" of data-model.md in full (stays by voucher; left; left and joined anew without a voucher; joined) and `HeardNothing`; cases in `…/test/domain/MeetingSuite.scala` for each of the four, and for a venue that was restarted
- [X] T040 [US3] Write `…/main/application/Returning.scala`: what follows an edge taking the seat when one held it before, after the seats are reported, in the order of data-model.md "Edge returns": say `HeardNothing` with since when; ask `Disclosing` again for each answer whose speaking had not finished or that was given while away and give it again or withhold it (`AnswerWithheld(EdgeReturned)`, then its notice and the smith's question to its asker); say again the notices said while away; it runs on a workflow step's own thread (trap of 2026-12-26)
- [X] T041 [US3] End every leave when the meeting ends with `NoEdge`, through the path `…/main/application/LeaveEnder.scala` already takes (FR-025), and show `edge: {away: {since, until}}` on `GET /meetings/{id}` in `…/main/api/MeetingsEndpoint.scala`
- [X] T042 [US3] In `edge/src/smith_edge/passing.py` and `edge/src/smith_edge/cli.py`: a second edge that is refused the take waits on `wanted` again and joins no venue (FR-026); on `SIGTERM` the edge gives the seat up with `stopping`; with cases in `edge/tests/test_passing.py`
- [ ] T043 [US3] Add `edge/Dockerfile` (the image runs `smith-edge` as a user with no home, read-only file system, no volume) and the edge to `local/` so that `ankka local up` and one command start two edges beside the service; verify item 3 of research.md "Verify at implementation" here, take the way it finds, and write what it found under "Found during implementation" in `specs/002-meeting-in-speech/research.md`
- [ ] T044 [US3] Break it once, each put back: (a) keep a claimed seat by its name when its voucher differs: "a seat the venue cannot say never left is an unidentified seat" goes red; (b) on return, speak the unfinished answer again without asking `Disclosing`: "an answer that became ready while the edge was away is given when it returns" goes red; (c) have the edge write the last utterance to a file: "the edge holds nothing of the meeting" goes red

**Checkpoint**: the edge can be killed at any moment of a meeting.

---

## Phase 6: User Story 4 - The smith speaks as a participant does (P2)

**Goal**: the smith's speech waits for a seat to finish, stops when a seat speaks, and stops for
good when a seat joins mid-answer.

**Independent Test**: a long answer is stopped within a second when a person speaks and still reads
whole; a seat joining mid-answer stops it and the meeting is told the rest went to the asker alone.

- [X] T045 [US4] Add to `…/test/features/SpeakingFeatures.scala` the steps for "the smith waits for a seat to finish before it speaks", "the smith stops speaking when a seat speaks" and "a reply the smith stopped speaking is kept whole", and to `…/test/features/DisclosureFeatures.scala` for "a seat that joins while an answer is being spoken stops it"; see them fail
- [X] T046 [US4] Add `AnswerWithheld(SeatJoined)` to `…/main/domain/Meeting.scala` and `…/main/application/MeetingEntity.scala`: when a seat joins while an answer's speaking has begun and not ended, the answer is from then on one given to the asker alone, with the characters spoken; `…/main/application/MeetingFollower.scala` says `RestAlone` to the meeting and asks the asker whether to give it to the meeting (FR-018); the rule holds whether or not a `stopped` arrives
- [X] T047 [US4] Show a reply's `spoken` in the record and an answer's `withheld` on `GET /meetings/{id}/answers/{answer}`, and what the smith said to the caller's own seat in the record, in `…/main/application/Library.scala` and `…/main/api/MeetingsEndpoint.scala` (meetings-http.md; FR-013, FR-017)
- [X] T048 [US4] Send `wait` from `SMITH_WAIT_FOR_SEAT` with every `speak` in `edge/src/smith_edge/passing.py`, and measure in `edge/tests/test_passing.py` that `stop` leaves within 1 second of `speech.began` arriving, 20 times (SC-006)
- [ ] T049 [US4] Break it once, each put back: (a) drop `AnswerWithheld` when a seat joins and rest on the venue's stop, with the venue started `--break V-09`: "a seat that joins while an answer is being spoken stops it" goes red; (b) have the edge not send `stop`, with the venue started `--break V-08`: "the smith stops speaking when a seat speaks" goes red

**Checkpoint**: the smith takes its turn and gives it up.

---

## Phase 7: User Story 5 - A scene played in speech, and a venue checked against the interface (P2)

**Goal**: the stage plays scenes in its stand-in venue with real edges, and checks any venue against
the interface rule by rule.

**Independent Test**: a text scene passes in a speech venue; the same with the edge stopped after
the third line passes; an expectation of words not spoken fails naming the line; `check-venue`
passes the stand-in and fails a venue that breaks one rule.

- [ ] T050 [US5] Add to `…/test/SceneSuite.scala` and `…/test/StageProcess.scala` the steps for the six scenarios this feature adds to `features/stage/scene.feature`; see them fail
- [ ] T051 [US5] Add to `stage/src/smith_stage/scene.py` what scene.md adds (`cue` `spoken`, `speaking`, `with`; `edge: stop`; `heard`; `expect.spoke`, `spoke-nothing`, `claims-again`), refusing `edge`, `heard` and `with` for a text venue before anything is played; with cases in `stage/tests/test_scene.py`
- [ ] T052 [US5] Add `--venue speech`, `--edges`, `--edge-command` and `--rate` to `play` in `stage/src/smith_stage/cli.py` and `stage/src/smith_stage/play.py`: start the stand-in venue and the edges, keep `--edges` of them running, seat each staged participant through the venue's seat routes, say each line there, claim by saying the claim code as a line, hold `expect.spoke` against `GET …/spoken` and never against the `said` stream, kill the edge that holds the seat on `edge: stop`; `sit` and `invite` take `--venue speech` and `--at`; with cases in `stage/tests/test_play.py`
- [ ] T053 [P] [US5] Add `spoke` to each reply and the `edge` entries to the report in `stage/src/smith_stage/report.py`, as scene.md "The report"; a scene played twice against a scripted model still gives the same report apart from its times
- [X] T054 [P] [US5] Write `stage/src/smith_stage/check_venue.py` and the command `check-venue` in `stage/src/smith_stage/cli.py`: one check for each rule V-01 to V-17, each reported kept or broken, exit `0` only when all are kept; with `stage/tests/test_check_venue.py` that runs it against the stand-in (all kept) and against the stand-in started with `--break` for each rule in turn (that rule broken, every other kept) (SC-004)
- [ ] T055 [P] [US5] Write the scenes `stage/scenes/speech-two-people.yaml`, `stage/scenes/speech-restart.yaml` (an `edge: stop` while the venue speaks, `claims-again: false`), `stage/scenes/speech-arrival-mid-answer.yaml` and `stage/scenes/speech-forty-questions.yaml` (40 questions, people with different permissions, `meeting-names-none-of` throughout), with invented projects and people only; add them to `…/test/ScenesSuite.scala`
- [ ] T056 [US5] Break it once, each put back: (a) hold `expect.spoke` against the `said` stream with the edges stopped: "an expectation of what the smith spoke is held against what the stage heard" goes red; (b) give the stand-in venue a route that posts an utterance to the service directly and use it in `play`: "a staged participant claims its seat by speaking its claim code" goes red

**Checkpoint**: every earlier story is shown by a scene, and the interface has a check.

---

## Phase 8: User Story 6 - Words heard are taken back like words typed (P3)

**Goal**: a person reads the words the smith heard them say and takes them back.

**Independent Test**: a person asks in speech, reads the words heard, takes them back; no place the
meeting is read from returns them.

- [X] T057 [US6] Add steps to `…/test/features/WordsFeatures.scala` for the two scenarios this feature adds to `features/meeting/words.feature`; see them fail, then pass with what T032 and T047 built; where "a person reads the words the smith heard them say" still fails, give the record the caller's own utterances in `…/main/application/Library.scala`
- [ ] T058 [US6] Break it once: keep the words heard in the `Heard` event as well; watch "words heard are taken back as words typed are" go red by a check in `…/test/features/WordsFeatures.scala` that reads the journal's events for the words; put it back

---

## Phase 9: Polish and the success criteria

- [ ] T059 Write `…/test/SpeechCriteriaSuite.scala`, one test a criterion, each printing what it measured: SC-001 (100 questions, scripted model with the delay the 2026-12-26 playing measured: given within 10 seconds in 95, something within 4 in all), SC-002 (`speech-forty-questions.yaml`), SC-003 (20 codes whole, 20 with one word wrong or missing), SC-005 (the edge killed at 10 moments of a scene, each edge's directory listed), SC-007 (every frame and body the service and the edges took over a scene is text, and after taking back no words are found within 5 seconds), SC-008 (6 participants, 60 lines, under 5 minutes, passing where it passes in text), SC-009 (50 sayings of every kind: `Marks.plain(marked)` equals the words kept); SC-004 and SC-006 are T054 and T048 and are named there
- [ ] T060 [P] Update `docs/limitations.md`: no venue that carries sound exists and nothing here was tried against one; how well a venue hears is the venue's; people who share a seat share its person's standing; a venue that is restarted makes everyone claim again; three words of the smith's own said back while it speaks are not heard; an answer for the asker alone is read and never spoken; what a person said while no edge held the seat is not kept
- [ ] T061 [P] Update `README.md` (what is built, the parts table, trying a meeting in speech on one machine) and `CLAUDE.md` (built and not built, `just edge`, the docs to read first for the interface, and under "Traps", dated, whatever cost time in this build)
- [ ] T062 [P] Add to `notes/sibling-requests.md` what the smith asks of the family's speech venue: the interface by its path, `check-venue` as the way to check a venue against it, and the person's first choice of Deepgram for hearing and ElevenLabs for speaking
- [ ] T063 [P] Write `edge/README.md`: what the edge is, what it is never told, its settings, how many to run, and that it runs on a read-only file system
- [ ] T064 Walk `specs/002-meeting-in-speech/quickstart.md` parts 1 to 5 on one machine and write what was seen, with the measurements of T059, under "Measurements" in `specs/002-meeting-in-speech/research.md`; correct the quickstart where a command differs
- [ ] T065 Run `just check`, `just service`, `just edge` and `just stage`; all green

---

## Dependencies

- Phase 1 before Phase 2; Phase 2 before every story.
- US2 (Phase 3) before US1 (Phase 4): an answer needs an asker.
- US3 (Phase 5) and US4 (Phase 6) each need US1, and not each other.
- US5 (Phase 7) needs US1 for its first scene, US3 for `speech-restart.yaml`, US4 for
  `speech-arrival-mid-answer.yaml`. T054 (`check-venue`) needs only T014 and T015.
- US6 (Phase 8) needs US1 and T047.
- Phase 9 needs every story.

Within Phase 2: T008 → T009 → T012, T013; T012 also needs T007 and T010; T010 → T011; T014 → T015 → T016; T016, T017 → T018 →
T019 → T020 → T021. T006, T007, T010, T014 and T017 touch files of their own.

## Parallel opportunities

- Phase 1: T002, T003, T004 beside T001.
- Phase 2: T006, T007, T010, T014 and T017 together; then the service line (T008, T009, T011,
  T012, T013) beside the stage and edge line (T015, T016, T018).
- Phase 4: T027, T028, T029 together, then T033 beside T030 to T032.
- Phase 7: T053, T054, T055 together once T052 is in.
- Phase 9: T060 to T063 together.

## Implementation strategy

The first thing worth showing is Phases 1 to 4: a person claims a seat in a speech venue by
speaking, asks, and the venue is given the answer to speak. Phase 5 is what the feature is named
for and is P1 with them: stop there and the description is met. Phases 6 and 7 make it fit to be
in a meeting and give the venue's project its check; Phase 8 shows a rule that already holds;
Phase 9 measures.

Every language the feature reaches: none (plan.md); no SDK sample and no page of ankka's
documentation is owed.
