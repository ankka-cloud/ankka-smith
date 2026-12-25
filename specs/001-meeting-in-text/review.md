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
