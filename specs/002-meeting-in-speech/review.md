# Review: 002, a meeting held in speech (`origin/main...HEAD`)

**Verdict:** Request changes

**What it does:** Lets the smith attend a meeting in a speech venue. A new Python process, the edge,
holds the smith's seat for one meeting and passes words between the venue and the service. The
service decides who is there after an edge is lost, what is spoken, and what is kept from the meeting
when a seat joins mid-answer. The stage gains a stand-in venue, scenes in speech and a checker for
the venue interface.

**Should it exist:** yes. It is the repository's second spec. Keeping every decision in `Meeting` and
nothing in the edge fits the principles in `CLAUDE.md`. Both blocking findings are in one small
function, the guard against the smith hearing itself.

**Read:** in full: `spec.md`, `plan.md`, `tasks.md`, the contracts, `data-model.md`, `quickstart.md`,
`docs/limitations.md`; `Meeting.scala`, `VenueEndpoint.scala`, `EdgeHold`, `EdgeWatch`, `Returning`,
`Sayings`, `Words`, `Waker`, `MeetingRows`, `MeetingFollower`, `Plain`, `Marks`, `Echo`,
`SpeechVenues`, `ClaimCode`, `Record`; all of `edge/src`; `speech_venue.py`, `check_venue.py`,
`frames.py`, `marks.py`, `speech_seat.py`, `speech_stage.py`, `play.py`; the added feature scenarios;
`SpeechCriteriaSuite`, `SpeechFixture`, `test_passing.py`, `test_check_venue.py`. In part: `research.md`
(from R-06 on), `MeetingSuite`, `RestartSuite`, the step files for speaking, hearing and the edge.
As a diff: the other changed main sources, CI, the descriptors, `README.md`, `CLAUDE.md`. Skimmed:
lockfiles, `claim-words.txt` (count and duplicates checked), `speech-forty-questions.yaml`. Opened
outside the diff: `Disclosing`, `QuestionWorkflow`, `ReleaseWorkflow`, `Library`, `LeaveEnder`,
`Addressing`. Not read: the remaining step files and stage tests, `StandInVenue.scala`,
`StageProcess.scala`, `VerifyFirstSuite`.

**Size:** 120 files, about +10,750 -290 without lockfiles, the word list and the stored journal; about
1,900 of that is documents. This is far past the size at which reading finds defects. The natural
split is the service with the interface, then the edge with the stand-in venue, then scenes and
`check-venue`. The commits already follow roughly that order, so no split is asked for now.

## Blocking

- `service/src/main/scala/smith/domain/Echo.scala:17` — issue (blocking): the smith's own question,
  heard back with the name in a spelling from `SMITH_HEARD_AS`, counts as a yes. `Echo.is` compares
  `Plain.words`, which does not map those spellings; `Meeting.heard` then uses `Plain.of`, which does.
  Confirmed with `heardAs = smyth` and the smith saying `Say "Smith, yes" or "Smith, no"`: a venue
  that reports "Smyth, yes or Smyth, no" gives `Echo.is == false` and `Addressing.answer ==
  Some(true)`. From the convener's seat, that lets a person read earlier answers with nobody having
  said yes. FR-008 forbids this, and so does the principle that an act starts only from a yes by the
  person asked.
  Suggestion: pass the manner to the guard and compare `Plain.of(heard, name, heardAs)` with
  `Plain.of(said, name, heardAs)`. Add the case to `EchoSuite`, and one through the endpoint.
  Resolved: the guard reads what was heard as a yes is read, spellings included; a test of the rule and a scenario through the venue and the edge, both red with the old guard, 6e86d00

- `service/src/main/scala/smith/domain/Echo.scala:20` — issue (blocking): an echo that ends inside a
  word is not recognised. `containsSlice` needs whole words, but a speech that is stopped (V-08, V-09,
  V-10) usually ends mid-word, and stops are routine here. Confirmed: "I am the smith, Smith. I answer
  question", cut from the arrival's "questions", gives `Echo.is == false`. Fed to `Meeting.heard` from
  a claimed seat, a cut arrival is kept as that person's utterance and becomes a question asked as
  them, because it names the smith. This breaks FR-008. The hearing scenario misses it because it only
  echoes a reply that finished; the stand-in already echoes `words[:characters]` on a stop.
  Suggestion: let the last word heard, and the first, match as part of a word of the saying when the
  run is otherwise long enough. Add a scenario that stops a reply while the seat echoes.
  Resolved: the first and last words may be parts of words, numerals included; a test and a scenario that stops a reply inside a word, both red with the old guard, 6e86d00

## Should fix

- `service/src/main/scala/smith/domain/Meeting.scala:831` — issue (non-blocking): a claim code that is
  misheard stays good for whoever says it next. Everybody in the call has heard all four words, but
  only a match spends the claim. Confirmed: Carol's code is heard as three words, Mallory says the
  whole code 20 seconds later, and Mallory's seat becomes Carol's, with her leave. The same holds for a
  code said while the edge is away. The code already refuses a claim in two like cases (over 12 words,
  or from an unnamed seat) because "everybody has heard it by then". The spec chose to let the person
  repeat the code, so this follows the spec, but the consequence is written nowhere.
  Suggestion: expected before merge, either way. State it in `docs/limitations.md`, or
  close it. Only the code's hash is kept, so part of a code cannot be tied to its claim; `meantACode`
  already guesses that one was attempted, and could be what asks the person for a new claim.
  Resolved: kept as FR-011 has it, by the person's decision; `docs/limitations.md` says what it risks and what to do, 540b97e

- `docs/limitations.md:48` — issue (non-blocking): the page says three or more of the smith's words are
  taken as an echo, but not that fewer are taken as the person's. `EchoSuite` fixes `Echo.is("Smith,
  yes", said) == false`, so that fragment heard back from the convener's seat is a yes. The trade is
  reasonable, since a person must be able to answer quickly, but it is an exception to FR-008's MUST.
  Suggestion: say so on this line and in FR-008.
  Resolved: said in `docs/limitations.md` and in FR-008, 540b97e

- `service/src/main/scala/smith/domain/Meeting.scala:1158` — issue (non-blocking): when an edge dies
  mid-speech the record says 0 characters were spoken. `SpeakingBegan` stores 0 and `HeardNothing`
  copies it, so `spoken` reads `{characters: 0, ended: "left"}`. An answer then withheld as
  `edge-returned` (line 1181) shows `spokenCharacters: 0`, which tells its asker the meeting heard none
  of a now-private answer when it may have heard most of it. FR-017 asks for how much was spoken.
  Suggestion: make the count optional and leave it out where nobody reported it.
  Resolved: the count is left out where the edge was lost before it could be told, in the record and in the answer; the person agreed the contract's change, 30cf53d

- `specs/002-meeting-in-speech/contracts/venue-interface.md:43` — issue (non-blocking): the interface
  gives `heard` no length limit, but the service refuses more than 4,000 characters
  (`VenueEndpoint.scala:167`). The edge then drops the utterance with one line on stderr, so a long
  stretch of speech is lost and nobody in the meeting is told. FR-005 says what a seat says MUST be
  kept. The venue is built from this page alone.
  Suggestion: put the limit in the `heard` row, and have `check-venue` or the edge name the breach.
  Resolved: the interface says at most 4,000 characters, which the person agreed; the stand-in tells a longer stretch in parts and the edge names the breach, ec602e3

- `edge/README.md:30` — issue (non-blocking): `SMITH_WAIT_FOR_SEAT` is described as "how long to wait
  to be let in". It is how long the venue holds the smith's speech while a seat is speaking, as
  `data-model.md` and `passing.py` have it. An operator who raises it for a slow door makes the smith
  slower to speak.
  Suggestion: "how long the venue holds the smith's speech for a seat that is speaking, `5s` unless
  set".
  Resolved: described as what it is, 540b97e

- Commit `567dc07` — todo: `ended` on `GET /meetings/{id}` changes from a time to `{at, why}`, and the
  commit has neither `!` nor a `BREAKING CHANGE:` footer, which `.githooks/commit-msg` asks of a
  breaking change. The pull request title becomes the squash commit, so marking it there is enough.
  Resolved: the pull request's title carries `!` and its body a `BREAKING CHANGE:` footer

## Nits

- `specs/001-meeting-in-text/data-model.md:57` — nitpick (non-blocking): still says a claim code is 3
  words of 2,048 and 33 bits. It is now 4 of 1,401. `contracts/meetings-http.md` of the same spec was
  corrected for `ended`.
  Resolved: 4 words of 1,401, 41.8 bits, 540b97e
- `service/src/main/scala/smith/Main.scala:49` — nitpick (non-blocking): `SMITH_EDGE_HOLD` takes any
  positive time, but edges renew every 2 seconds, so 2 seconds or less loses every hold. Refuse it at
  start.
  Resolved: less than 3 seconds is refused at the start, ca2ea57
- `edge/src/smith_edge/passing.py:127` — nitpick (non-blocking): "the hold is lost" is not the only
  reason `joined` is refused. A venue seat whose id is `unnamed` is refused too, and the edge then keeps
  the seat and never speaks again. Reserve the id in the interface, or end the hold here.
  Left: nit. Reserving the id changes the interface; no venue that makes its own ids would give it
- `edge/Dockerfile:4` — nitpick (non-blocking): both base images are pinned by tag and not by digest,
  and no CI job builds the image, so a break in it shows only when an operator builds it.
  Left: nit. The service's image is pinned the same way; both belong in one change
- `service/src/main/scala/smith/api/VenueEndpoint.scala:30` — nitpick (non-blocking): `began` here, and
  `at` in `SeatsBody` and `SpokenBody`, are required or documented by `edge-http.md` and then ignored.
  Use them or say that the service's clock is what counts.
  Resolved: the code says that the service's clock is what counts, ca2ea57
- `service/src/test/scala/smith/SpeechCriteriaSuite.scala:32` — nitpick (non-blocking): a stray
  backslash in "installation\'s".
  Resolved: removed, ca2ea57

## Questions

- `service/src/main/scala/smith/api/VenueEndpoint.scala:93` — thought: each idle edge's `wanted` call
  queries the view five times a second for as long as it waits. That is nothing for two edges; with the
  recommended one per meeting and a spare it grows with the installation. No answer is needed now.
  Answered: right, and cheap at the numbers an installation runs. A waiting call that is woken by the view is the change to make if edges are run by the hundred

## Praise

- `service/src/main/scala/smith/domain/Meeting.scala:585` — praise: `withholdUnspoken` covers answers
  that wait their turn as well as the one being spoken, and rests on neither the venue's stop nor the
  edge's. With `speaks` checked again as each answer leaves the service, and the edge dropping what was
  on its way when somebody joined, no gap was found in FR-018.
- `stage/tests/test_check_venue.py:35` — praise: each of the 17 rules is broken alone, and exactly that
  check must fail. This is the repository's own question about tests, asked of the checker itself.
- `edge/src/smith_edge/venue.py:139` — praise: refusing redirects keeps the venue key from going to an
  address the operator did not list.

## Checks applied

General groups applied: correctness, design and scope, error handling, concurrency and state, security,
data (stored events and state, by `RestartSuite`'s stored journal), performance, tests, observability,
API and compatibility, dependencies and build, documentation, commit and PR hygiene. Skipped: SQL
migrations, since there are none.

Languages: `pr-review-scala` and `pr-review-python`, all groups. scalafmt, `-Wunused:all` and
`-Werror` in CI, and ruff `E F I UP B ASYNC SIM` were left to the tooling.

Project rules: `CLAUDE.md`, the commit hook, the pull request template. There is no `REVIEW.md`,
contributing page or docs check, and no rule here that asks for samples in several languages.
`plan.md` says the feature reaches no SDK language, and the diff agrees, so no sample is owed.

Tests run: `edge` 31 passed and ruff clean; `stage` 191 passed; `just check` 0 findings in 138
scenarios. The two blocking findings and the claim-code finding were confirmed at the level of the
domain rules, by a throwaway suite in a copy of `service/` outside the repository; they were not played
through a venue and an edge. Not run: the service's suites, which need Docker and many minutes, so the
measurements in `research.md` are taken as written.
