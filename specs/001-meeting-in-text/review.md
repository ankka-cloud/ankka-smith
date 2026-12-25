# Review: 001, a meeting in text (`origin/main...HEAD`)

**Verdict:** Request changes

**What it does:** Adds the smith as an ankka service. People claim seats in a text meeting, ask
questions, and are answered from readings made with their own leave. An answer goes to the meeting
only when everybody present may make its readings, and otherwise to the asker alone until they say
yes. It also adds the text venue, the staged participants and the scenes that play against it.

**Should it exist:** yes. It is the repository's first spec, and the design (leaves instead of an
authority of the smith's own, a basis recorded by the tools, rules held in one pure module) fits the
principles in `CLAUDE.md`. The four blocking findings are places where the build falls short of that
design; none asks for a redesign.

**Read:** In full: the Scala under `service/src`, `stage/src`, `stage/tests`, the build and CI files,
the README files, `docs/limitations.md`, the glossary diff, spec, plan, tasks, research, data model,
quickstart, the four contracts, and the answering, showing, words and addressing features. In part:
`claiming.feature`, `two-people.yaml`. Not read: `attending.feature`, `scene.feature`, the other
scenes, `claim-words.txt`, `notes/`, `checklists/`, `stage/uv.lock` (lockfile). Outside the diff:
ankka's pages on consumers, consistency, views and error codes, and its v0.23.0 source by search. The
claim and leave protocol deserves a second reader with a security background.

**Size:** 118 files, +15467 -18, of which about +15157 is hand-written. That is far past what one
review can be relied on to cover. A split I would accept: the domain rules with claims and
answering; disclosure and earlier answers; the stage; the surface; taking words back.

## Blocking

- `service/src/main/scala/smith/domain/Disclosure.scala:27` — issue (blocking): only readings that
  were *answered* are held against the people present, so a failed reading is told to people who may
  not make it. Run: Carol may read shop and payroll, Dev only shop, and payroll's service does not
  answer. The answer went to the meeting ending "I could not read GET /services/payroll/runs.", and
  Dev's `GET .../answers/{id}` listed that reading. Dev learns that the project and the service
  exist. FR-018 says "every reading in its basis". `contracts/readings.md:41` narrows that to
  answered readings and `DisclosureSuite.scala:41` asserts the narrowing, so both change too.
  Suggestion: use every reading in the basis in `Disclosure.of` and in `Disclosing.askings`, and
  treat one that cannot be asked about as not readable.
  Resolved: every reading in the basis is asked about and held against each person, and one that cannot be asked about keeps the answer with its asker; the contract changed as the person decided, bc5d5c5 and 937f1d0

- `service/src/main/scala/smith/api/MeetingsEndpoint.scala:287` — issue (blocking): the meeting's
  surface shows a late arrival what an earlier answer was about, without the convener's yes. Run:
  Carol was answered about payroll while alone, then Dev, who may not read payroll, claimed a seat.
  Dev's read of the answer was a 404, as it should be. Dev's `GET .../surface` was a 200 with
  `"anchor":{"kind":"project","id":"payroll"}`. FR-034 and FR-035 forbid it, as does "what the
  meeting hears or sees" in `CLAUDE.md`, and `docs/limitations.md` does not mention it. The stream
  at line 289 reads the same row. `MeetingSurface.onMessage` does nothing when a person becomes
  present (`MeetingSurface.scala:56`).
  Suggestion: hold what the endpoint serves to `mayRead` for the answer the surface came from, and
  return the surface to "presence" when somebody arrives who may not read it. The consumer alone
  leaves a gap between the arrival and the event being handled.
  Resolved: the endpoint and the stream give each person the surface at rest unless an answer they may read is about the same thing; the shared surface is not reset, as the person decided, 937f1d0

- `stage/src/smith_stage/server.py:60` with
  `service/src/main/scala/smith/api/MeetingsEndpoint.scala:123` — issue (blocking): anyone who knows a
  seat's id can speak from it, and every person present is given every seat's id. Run: a bare
  `POST /meetings/m-1/seats/{Carol's seat}/say` with "Smith, yes" answered 202 and reached the smith
  as said by Carol. `GET /meetings/{id}` gave Dev the ids of all seats; the record gives them again
  at line 208. So Dev can release Carol's private answer, or ask with Carol's permissions, which
  FR-007 and FR-033 rule out. The venue listens on 127.0.0.1, which limits this to people on one
  machine, but that is how it is meant to be used.
  Suggestion: have `sit` return a secret for the seat, and have `say` require it.
  Resolved: `sit` gives the seat a key and `say` refuses without it, 3994d84

- `service/src/main/scala/smith/application/MeetingFollower.scala:73` — issue (blocking): one
  utterance whose words were never kept silences its meeting for good, and other meetings with it.
  `VenueEndpoint.scala:54-61` records `Heard` and then keeps the words in a second call. If the
  service stops between them and the venue does not send again (it gives up after 30 seconds, or was
  stopped too), the follower throws on that event at every delivery. Run: I recorded a `Heard`
  without its words and then asked a question in that meeting and in six others. After 40 seconds
  the broken meeting's questions and those of one of the other six were still unanswered; the
  remaining five were answered. The follower reads four ranges of meetings by default, so a stuck
  event holds up everything in its range. FR-016 says every question ends.
  Suggestion: keep the words before `Heard` is recorded, or stop waiting after a bound measured from
  the utterance's time and end the question as unanswered. Add a test that leaves the words out.
  Resolved: the consumer no longer waits; the question's own work waits for the words within its limit and then ends it as unanswered, 937f1d0

## Should fix

- `service/src/test/scala/smith/features/AddressingFeatures.scala:19` — issue (non-blocking): the
  `Then` step sets the way of addressing when it is not the expected one, so the scenario for the
  default (`addressing.feature:11`) cannot fail. With the default changed to "by judgement" in a
  copy, that scenario stayed green; only the one at line 38 went red, and by accident of its own
  steps. This is the project's own question, "could this check pass while the thing it checks is
  false?". Suggestion: a `Given` that sets and a `Then` that only asserts.
  Resolved: a `Given` of its own sets it and the `Then` only asserts, 26d2f0e
- `service/src/main/scala/smith/application/QuestionWorkflow.scala:126` — issue (non-blocking): when
  every reading fails, the smith says "I can read nothing as Carol that answers the question." and
  names no reading. Confirmed by a run in which the one service asked about did not answer. FR-014
  and FR-016 require what it read and what failed to be named, and the sentence points at Carol's
  permissions when the cause is an outage. Suggestion: tell "nothing readable" from "everything
  failed", and name the failures to the asker.
  Resolved: a question every reading failed for names them to its asker, 937f1d0
- `service/src/main/scala/smith/application/QuestionWorkflow.scala:41` — issue (non-blocking): the
  limit covers only the answer step. Judging (20 seconds) comes before it, and giving (20 seconds,
  retried twice) after it, so a question can end well past the 60 seconds of FR-016. Suggestion:
  count one deadline from the time the question was asked.
  Resolved: the time to answer is counted from the utterance, less what the askings may take, 937f1d0
- `service/src/main/scala/smith/application/Disclosing.scala:13` — issue (non-blocking): askings are
  made one after another, people times readings, inside a 20-second step. With several people and a
  slow installation, a finished answer is lost and reported as "There was no answer in time."
  Suggestion: ask in parallel under a bound, and give to the asker alone when askings run out of
  time.
  Resolved: askings run side by side, 16 at a time, within a quarter of the limit; one not back is "cannot say", 937f1d0
- `service/src/main/scala/smith/domain/Record.scala:48` — issue (non-blocking): the context holds
  answers given after the question was asked. A pure probe with q-2 asked at second 2 and q-1
  answered at second 5 put q-1's answer in q-2's context. FR-039 says a question must not rest on an
  answer "that had not been given when it was asked". Suggestion: keep only answers whose sequence
  number is below the question's.
  Resolved: only answers given before the utterance are in its context, bc5d5c5
- `service/src/main/scala/smith/api/MeetingsEndpoint.scala:268` — issue (non-blocking): with two
  private answers waiting, both tell the asker to say "Smith, yes", but a yes releases only the open
  one. Confirmed: q-3 and q-4 showed the same words, and one yes released q-3 alone. `open` is false
  on the second, but its sentence says otherwise, so an asker can release the answer they did not
  mean. Suggestion: give the sentence only for the open ask, and say which question it is about.
  Resolved: only the open question says how to say yes; it is read inside the answer it is about, 937f1d0
- `service/src/main/scala/smith/application/ReleaseWorkflow.scala:24` — issue (non-blocking): after
  five failed retries there is no failover, so an asker who said yes is never told that the answer
  was not given. Suggestion: fail over to a step that tells them.
  Resolved: it fails over to telling the asker, who is asked again. The rule is tested; the failing over itself is not, bc5d5c5 and 937f1d0
- `service/src/main/scala/smith/api/MeetingsEndpoint.scala:289` — issue (non-blocking): presence is
  checked when the surface's stream opens and not again, so a person who leaves goes on receiving
  the surface until the connection closes. Suggestion: end the stream when they leave.
  Resolved: the stream looks again every second and ends when the person is no longer present, 937f1d0
- `service/src/main/scala/smith/application/Library.scala:81` — suggestion (if-minor): each open
  `said` stream filters and sorts on JSON fields every 200 ms, over a table holding every meeting.
  ankka's views page says such queries need an expression index, and none is declared. Suggestion:
  add the index, or follow the meeting's own rows.
  Resolved: the stream reads the next saying by its key and makes no query, 937f1d0
- `service/src/main/scala/smith/domain/Meeting.scala:372` — suggestion: an utterance has no length
  bound of the smith's own, and every run of three words in it is hashed against every claim, inside
  the entity. One long utterance is many guesses at a code. Suggestion: refuse a claim attempt in an
  utterance much longer than a claim, and bound `words` in `VenueEndpoint`.
  Resolved: 4,000 characters at most, refused with 400, and a code is looked for in at most 12 words, bc5d5c5 and 937f1d0
- `docs/limitations.md:15` — issue (non-blocking): "only its `GET` routes tagged `reading`" is not
  what the code does. `Readings.scala:264` takes every `GET`, and any other method marked
  `x-ankka-reads`, as the contract says. An operator would believe that untagged routes are out of
  reach. Suggestion: state the rule the code applies.
  Resolved: the page states the rule the code applies, 747c651

## Nits

- `stage/src/smith_stage/server.py:60` — nitpick (non-blocking): a refusal from the smith, such as a
  409 for an ended meeting, comes out of `say` as a 500; `sit` translates it.
  Resolved: 3994d84
- `stage/src/smith_stage/venue.py:114` — nitpick (non-blocking): anything but `httpx.HTTPError`, a
  malformed event for one, ends the task that follows the smith without a word.
  Resolved: it is said on the error output and following goes on, 3994d84
- `specs/001-meeting-in-text/plan.md:118` — nitpick (non-blocking): the plan names
  `UtteranceWords.scala` and `SaidWords.scala`; both are in `Words.scala`. The data model has the
  same kind of drift.
  Resolved: 747c651
- `service/src/test/scala/smith/CriteriaSuite.scala:62` — nitpick (non-blocking): absence is
  asserted after a fixed sleep, here and in `AddressingFeatures` and `DisclosureFeatures`. A slow
  machine passes these for the wrong reason. Waiting for a later utterance to be handled is firmer.
  Left: nit
- `service/src/test/scala/smith/features/EarlierFeatures.scala:68` — nitpick (non-blocking): the step
  "has said yes to … reading" records no such yes; it relies on nothing having been given. The
  comment says so, and `CriteriaSuite` covers the real case, but the step's words are not true.
  Left: nit

## Questions

- `service/src/main/scala/smith/application/Readings.scala:236` — question: can a parameter of `..`
  reach a path the document does not describe? URL encoding leaves dots alone, so `/orders/{id}`
  becomes `/orders/..`. A test that sends `..` and looks at the path the service receives would
  settle it; `ReaderSuite` tries only `../a b`.
  Answered: yes, it could. `.` and `..` are refused now and nothing is sent, 937f1d0
- `service/src/main/scala/smith/domain/Record.scala:61` — question: is it intended that only earlier
  *answers* keep an answer private? Earlier *utterances* that somebody who arrived later may not read
  are also in front of the model, and the answer can repeat them. A line in the limitations page
  would do if so.
  Answered: it is intended for what people said, which was said to the meeting by a person and not read from a system. The limitations page says so, 747c651

## Praise

- `service/src/main/scala/smith/domain/Meeting.scala:193` — praise: the rules are pure and take the
  time from their caller, and who is present is checked again when an answer is given or released.
  That closes the race where somebody arrives while an answer is on its way.
- `service/src/test/scala/smith/CriteriaSuite.scala:97` — praise: words taken back are searched for
  in the whole database and not only through the API, which is the check that principle needs.
- `docs/limitations.md:28` — praise: it is plain about what an unclaimed seat costs the meeting.

## Out of scope

- note: a leave given just after a meeting ended stands until its own bound. The specification's
  documents say so, so it is recorded here only for the next spec.
- note: SC-001 to SC-004 and part 3 of the quickstart need a real model and installation. They are
  openly marked as not run, and still are.

## Checks applied

- **General checklist:** correctness, design, errors, concurrency, security, performance, tests,
  operability, API, dependencies, documentation, commits. Data and migrations skipped: there is no
  earlier version or schema. The skill's reference files were not opened; its summaries were used.
- **Language skills:** `pr-review-scala` and `pr-review-python`, all groups.
- **Project rules:** `CLAUDE.md`, the commit hook and the pull request template.
- **Samples in every language:** the repository has no `REVIEW.md`, contributing page or docs check
  that states this rule, and the plan says no languages are reached, so no finding is owed.
- **Left to tooling:** scalafmt, `-Wunused:all` with `-Werror` in CI, ruff.
- **Run, in a copy of `HEAD` outside the worktree:** the service suite, 184 passed, with the format
  checks; the stage, 68 passed, with `ruff check` clean; the feature checker, 0 findings in 90
  scenarios. Findings marked "Run" or "Confirmed", and the context probe, come from temporary tests
  in that copy, since removed or left out of the worktree. The other findings are from reading.
- **Not run:** anything against a real model, a real installation or a deployed service.

## Second round

Review of the fixes, `6b5bbc5...HEAD` (3994d84 to 4086ce3), with a fresh context.

**Verdict:** Request changes

**What it does:** Answers the first report. A seat is spoken from with a key, every reading is held
against the people present, a later arrival is shown a surface at rest, one limit runs from the
utterance, askings run side by side, and an utterance and a claim code's sentence have a limit.

**Should it exist:** yes. The fixes are small, and sit where the rule they repair already was. The
three decisions in `research.md` are built as they are written. One has a consequence that breaks a
requirement, which is the blocking finding.

**Read:** The whole diff. In full around it: `Meeting.scala` from its events on, `Record`,
`Disclosure`, `Reading`, `Presence`, `Disclosing`, both workflows, `MeetingFollower`,
`MeetingSurface`, `Library`, `Sayings`, `AnswerEntity`, `Words`, `Waker`, both endpoints, the stage's
venue and server, the test fixture. In part: `Readings.scala`, `Wiring.scala`, `cli.py`, `spec.md`
(FR-005 to FR-039 and the edge cases). Outside the repository: ankka-surface's `Surface.scala` and
its stream contract. Not read again: the rest of the first round's change.

**Size:** 35 files, +701 -94, of which 204 lines are the first report. It can be reviewed whole.

### Blocking

- `service/src/main/scala/smith/domain/Meeting.scala:376` — issue (blocking): a claim code said in
  more than 12 words is kept, shown to everybody and still good, so somebody else can claim a seat as
  that person. Run: Eve said "Hi everyone, this is Eve here, and my claim code is …" with her code.
  The utterance was kept as an ordinary one and her seat stayed unclaimed. Mallory then said the three
  words from another seat, and that seat became Eve's. Mallory can now ask with Eve's permissions,
  for as long as the seat is there. FR-006 says a code must not be kept as an utterance's words, and
  the spec's edge case says a code everybody sees "has already been used by then"; both were true
  before this change. `docs/limitations.md:42` says the code is not found, and not that it stays
  good. This does not question the limit of 12 words, which was decided: a long sentence can go on
  claiming nothing.
  Suggestion: look for the code in a longer utterance too, and where one is there refuse the claim
  and keep none of the words, so the person starts another. A guess in a long utterance then wins
  nothing. Test it with the sentence above.
  Resolved: the code is found in an utterance of any length; in one over 12 words its claim is refused, its leave ended and its words not kept, as the person decided, ca4c298

### Should fix

- `service/src/main/scala/smith/domain/Meeting.scala:588` with
  `service/src/main/scala/smith/application/Sayings.scala:71` — issue (non-blocking): "I could not
  give the meeting your answer. Should I try again?" can take a yes that gives another answer. Run:
  Carol had private answers q-3 and q-4 waiting and said yes to q-3, which opened q-4. q-3 could not
  be given, and she was told to say "Smith, yes" to try again. Her yes went to q-4, a private answer
  she was not asked about in that sentence. It needs a failed release and a second answer waiting, so
  it is rare, but what it gives away cannot be taken back. It is the defect the first round found in
  `MeetingsEndpoint.scala:268`, in a new sentence. Suggestion: ask for the yes only where the new ask
  is the open one, name the question it is about, and otherwise say that it will be asked again.
  Resolved: it asks for the yes only where that answer is the open one. It does not name the question, because the venue carries the sentence and is not told what was asked, ca4c298
- `service/src/main/scala/smith/application/QuestionWorkflow.scala:174` — issue (non-blocking,
  if-minor): giving can still pass the limit of FR-016. From reading, not run: at the default limit
  the askings may take 10 seconds, and `settle` makes them again when somebody comes or goes. Two slow
  rounds use up the step's 20 seconds. The step is then tried twice more, so a question can end about
  a minute late, and a finished answer be lost as "There was no answer in time." Suggestion: give all
  rounds of `settle` one deadline, and give to the asker alone when it passes.
  Resolved: every round of askings shares one deadline, after which the answer goes to its asker alone. No test makes two slow rounds, ca4c298
- `service/src/main/scala/smith/application/Readings.scala:243` — issue (non-blocking, if-minor): an
  empty parameter still makes the path another one. Run: `get_order` with an empty `id` sent
  `/orders/` and was recorded as an answered `GET /orders/{id}`. Many services answer that path with
  the whole list, so the basis would name a reading that was not made. The test above it is called "a
  parameter cannot make the path another one". Suggestion: refuse an empty value as `.` and `..` are.
  Resolved: an empty value is refused as `.` and `..` are, ca4c298

### Nits

- `stage/src/smith_stage/venue.py:120` — nitpick (non-blocking): an event that is not JSON is read
  again for ever. `last` does not move past it, so the stream is reopened at the same place. Run: with
  one bad event before a good one, the same line was printed every half second and the good event never
  arrived. Suggestion: skip the one bad event inside `_said` and go on reading the same stream.
  Resolved: the one event is passed over on the same stream, 9f27f8d
- `stage/src/smith_stage/cli.py:139` — nitpick (non-blocking): a refusal ends `smith-stage sit`, and
  the seat with it. The new `400` for a long utterance makes that easier to reach: one pasted text
  costs the person their claimed seat. Printing the refusal and reading on would do.
  Resolved: a `400` is printed and the seat goes on, 9f27f8d

### Praise

- `service/src/main/scala/smith/application/MeetingSurface.scala:133` — praise: what a person may see
  is worked out when they look, from the same rule as the record, so there is no gap between an
  arrival and an event being handled. Reading the meeting after the surface closes the other race.
- `service/src/test/scala/smith/CriteriaSuite.scala:75` — praise: one test takes the late arrival
  through the read, the stream, the convener's yes and leaving. It went red when I took the rule out.

### Out of scope

- note: the two nits left in the first round are still there, as it says.

### Whether each resolution holds

| First round | Holds |
|---|---|
| Blocking 1, failed readings (`Disclosure.scala`) | Yes. `CriteriaSuite` covers it over HTTP |
| Blocking 2, the surface for a late arrival | Yes, the read and the stream |
| Blocking 3, speaking from another's seat | Yes. The id alone, or a wrong key, is a `403` |
| Blocking 4, words that were never kept | Yes. The follower waits for nothing |
| The default way of addressing | Yes. Its scenario went red with the default changed |
| Every reading failed | Yes |
| One limit from the utterance | In part: working an answer out, yes; giving it, no (above) |
| Askings side by side | Yes for one round; see giving, above |
| The context of a question | Yes |
| Two private answers, one yes | In part: `giveToMeeting` is right; the new `NotReleased` sentence has the same defect (above) |
| A release that fails | In part: the asker is told, with the sentence above. No test makes the step fail over, as its resolution says |
| The surface's stream after leaving | Yes |
| The `said` stream's query | Yes |
| The length of an utterance | Both limits are there as decided; the second leaves a code good (blocking) |
| `docs/limitations.md`, what can be read | Yes |
| Nit: a refusal out of `say` | Yes |
| Nit: a malformed event | No: it is said, but following does not go on (above) |
| Nit: names in the plan and data model | Yes |
| Question: `..` in a path | Yes for `.` and `..`; an empty value is left (above) |
| Question: earlier utterances | Yes. The limitations page says it |

The three decisions: every reading is asked about, as written. A later arrival sees the surface at
rest, as written, with the exception the contract gives for an answer about the same thing. The two
limits are as written.

### Checks applied

- **General checklist:** correctness, design, errors, concurrency, security, performance, tests, API,
  documentation, commits. Skipped: data and migrations, dependencies (neither is touched). The
  skill's reference files were not opened.
- **Language skills:** `pr-review-scala`, `pr-review-python`, all groups that the diff touches.
- **Project rules:** `CLAUDE.md`. There is no `REVIEW.md`.
- **Left to tooling:** scalafmt, `-Wunused:all`, ruff.
- **Run, in copies of `HEAD` outside the worktree:** the service suite with the format checks, 195
  passed; the stage, 68 passed, `ruff check` clean; the feature checker, 0 findings in 90 scenarios.
  Findings marked "Run" come from temporary tests there. Two behaviours were broken on purpose, the
  surface's rule and the default way of addressing, and their tests went red.
- **Not run:** a real model, a real installation, a deployed service.
