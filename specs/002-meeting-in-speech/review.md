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

## Second round

The fixes to the first round, `6dc0d9c...9114dc4`.

**Verdict:** Request changes

**What it does:** Widens the guard against the smith hearing itself to respelt names and speech cut
inside a word, leaves out how much was spoken where nobody knows, gives an utterance a longest length,
refuses a hold no edge could keep, and writes down two risks.

**Should it exist:** yes. Each commit answers findings of the first round and nothing else.

**Read:** the whole diff, in full. Opened outside it: `Plain`, `Addressing`, `Sayings`,
`MeetingFollower`, `VenueEndpoint` and the rest of `passing.py`; in part `Meeting`,
`MeetingsEndpoint`, `speech_venue.py`, `MeetingSuite`. The rest of the feature was not read again.

**Size:** 25 files, +256 -48, without this report. No split is needed.

**Whether each resolution holds**

| First round | Resolution | Holds |
|---|---|---|
| Blocking 1, a respelt name | 6e86d00 | in part: not where the speech is also cut inside the name. See Blocking |
| Blocking 2, an echo cut inside a word | 6e86d00 | in part: the same case. Alone, it holds |
| A misheard claim code | 540b97e | yes, as decided |
| Fewer than three words | 540b97e | in part: the number is wrong for a name of two words or more. See Should fix |
| 0 characters after a lost edge | 30cf53d | yes for a lost edge; it now also hides a 0 that is known. See Should fix |
| No limit on `heard` | ec602e3 | yes |
| `SMITH_WAIT_FOR_SEAT` | 540b97e | yes |
| `ended` is a breaking change | the pull request's title and body | cannot be checked: there is no pull request yet, and no commit carries the mark |
| Claim code in the 001 data model | 540b97e | yes |
| `SMITH_EDGE_HOLD` too short | ca2ea57 | yes |
| `joined` refused; image digests | left | the reasons are fair |
| `began` and `at` ignored | ca2ea57 | yes |
| Stray backslash | ca2ea57 | yes |
| `wanted` polling | answered | yes |

### Blocking

- `service/src/main/scala/smith/domain/Echo.scala:33` — issue (blocking): the smith's own question,
  heard back, still counts as a yes in two cases, though what is heard is a run of its own words. FR-008
  forbids both, and neither is the short fragment that FR-008 and `docs/limitations.md` now allow.
  Each gave `Echo.is == false` and `Addressing.answer == Some(true)` for `Say "Smith, yes" or "Smith,
  no"`:
  - A respelt name in speech that was cut inside a name. With `smyth` in `SMITH_HEARD_AS`, "Smyth, yes
    or Smyt". With `the smith`, "The Smith, yes or the". The respelling is only read whole, so the cut
    one matches neither reading: `Plain.of` leaves it as it is, and the raw words differ earlier.
  - A stretch that runs from one saying into the next: "Smith, yes or Smith, no. I am reading." Each
    saying is compared by itself, so a run across two is in neither. The venue speaks its queue with
    no gap, and a loudspeaker's sound over both may be one stretch of speech.

  From the seat of the person asked, either opens the earlier answers with nobody having said yes.
  Suggestion: compare with everything `spokenAt` returns joined in order, as well as with each; and
  let the last word heard be the start of any spelling of the name, not only of the name. Since what
  the guard misses becomes a yes, a second rule is worth more than a wider match: while the smith's
  question is being spoken, or was a moment ago, take a yes only from `Addressing.bareAnswer`. That
  removes the yes from both cases and from the misheard echo below; the wider match is still needed, or
  the echo is kept as the person's utterance and, naming the smith, asked as their question. Add each to `EchoSuite` or `MeetingSuite`.
  Resolved: the guard compares with the lingering sayings joined as well as singly, and reads a name cut inside any of its spellings; and while the smith asks something aloud, only a bare yes or no answers it, and more asks nothing. Tests of each, red without it, 24a7330

### Should fix

- `docs/limitations.md:48` — issue (non-blocking): an echo with one word misheard is taken as the
  person's, whatever its length, and the page does not say so. "Smith, yes, our Smith, no" and "Smith,
  yes or Smith, know" both pass the guard and are a yes. Recognising speech from a loudspeaker makes
  this likelier than the two-word fragment that is written down.
  Suggestion: the `bareAnswer` rule above removes the yes. Without it, say this here and in FR-008.
  Resolved: the bare yes rule takes the yes away, 24a7330; the page and FR-008 say what is still a yes, 1eb42cb
- `service/src/main/scala/smith/domain/Echo.scala:23` — issue (non-blocking): the run is now the
  name's words and two more, so "fewer than three" in FR-008 and "three of its words or more" in
  `docs/limitations.md` hold only for a name of one word. For `old smith` it takes four: "may Eve
  read", heard back, is kept as the seat's utterance, and it was not before this fix. The three words
  "Old Smith, yes" are a yes.
  Suggestion: keep three words as the run, and let through only a bare yes or no. Or correct both texts.
  Resolved: both texts corrected, 1eb42cb. The run stays the name and two more: with three, nobody could say yes to a smith named by two words while it speaks
- `service/src/main/scala/smith/domain/Meeting.scala:1187` — issue (non-blocking, if-minor): an answer
  kept from the meeting before the venue began it now has no `spokenCharacters`, where it had a
  correct 0. A seat that joins while an answer waits its turn does this: the edge drops it, so no
  `spoken` ever follows. `meetings-http.md` says the count is left out where it is not known, so its
  asker cannot tell that the meeting heard none of it. Confirmed on `Meeting`: `speaking` has no entry
  and `withheld` has `None`.
  Suggestion: for `SeatJoined`, with an edge holding the seat and no `began`, store `Some(0)`. The edge
  tells of a beginning and of a seat in order, so this is known. A later `SpeakingStopped` still corrects it.
  Resolved: 0 where a seat joined before it began, and left out only where it is not known, 24a7330

### Nits

- `service/src/test/scala/smith/features/HearingFeatures.scala:129` — nitpick (non-blocking): a
  `println` left from debugging prints everything the smith said.
  Resolved: removed, 24a7330
- `service/src/main/scala/smith/domain/Echo.scala:23` — nitpick (non-blocking): the name's length is
  counted with `Spoken.words`, but the words compared have numerals spelt out. With the name `smith 42`,
  a person's "Smith 42, yes" is four words, reaches the run and is dropped as an echo. Count
  `Plain.words(manner.name)`.
  Resolved: counted with numerals spelt out, 24a7330
- `edge/src/smith_edge/passing.py:47` — nitpick (non-blocking): Python counts code points and the
  service counts UTF-16 units, so 4,000 characters that include emoji are refused with no reason given.
  Count code points in `VenueEndpoint`, or say in the interface what a character is.
  Resolved: the service counts code points too, 24a7330
- `specs/002-meeting-in-speech/data-model.md:140` — nitpick (non-blocking): the least hold, 3 seconds,
  is written only in the code and its error. `service/README.md` lists none of this feature's settings
  for the service.
  Resolved: `service/README.md` lists the settings of speech and the least hold, 1eb42cb

### Praise

- `service/src/test/scala/smith/features/HearingFeatures.scala:127` — praise: the scenario first
  asserts that what is heard back would be a yes without the guard, so it cannot pass for want of one.
- `docs/limitations.md:52` — praise: the claim-code entry says what is at risk, for how long, and what
  to do about it.

### Checks applied

General groups: correctness, design and scope, error handling, concurrency and state, security, data
(stored counts read as before), tests, API and compatibility, documentation, commit hygiene. Skipped:
performance, dependencies, SQL migrations; nothing here touches them. Languages: `pr-review-scala` and
`pr-review-python`. Project rules: `CLAUDE.md`, the commit hook, the pull request template. There is
still no `REVIEW.md`, contributing page or docs check, and no rule that asks for samples in several
languages, so none is owed.

Tests run: `just check` 0 findings in 140 scenarios; `edge` 33 passed and `stage` 193 passed, ruff
clean. In a copy outside the repository: `EchoSuite`, `MeetingSuite` and `SettingsSuite` passed, and
`HearingFeatures` passed, 8 scenarios. The cases above were confirmed there at the level of the domain
rules, by throwaway tests; they were not played through a venue and an edge. Not run: the other
service suites, and the new scenarios against the old guard, so that they were red is taken as written.

## Third round

The fixes to the second round, `9114dc4...4a9f48b`.

**Verdict:** Request changes

This is the verdict for the whole branch, taking it that the pull request's title carries `!` and its
body a `BREAKING CHANGE:` footer. One finding blocks, and it is what is left of the second round's.

**What it does:** Compares what is heard with everything the smith was just saying, joined; reads a
name cut inside any of its spellings; takes only a bare yes while the smith's question is spoken;
stores 0 characters for an answer kept back before it began; counts code points; lists the settings.

**Should it exist:** yes. Each change answers a finding of the second round and nothing else.

**Read:** the whole diff, in full. Opened outside it: `Addressing`, `Plain`, `Sayings`, `passing.py`,
`venue-interface.md`; in part `Meeting`, `VenueEndpoint`, `speech_venue.py`, `MeetingSuite`,
`data-model.md`, `docs/limitations.md`. The rest of the feature was not read again.

**Size:** 9 files, +118 -21, without this report. No split is needed.

**Whether each resolution holds**

| Second round | Resolution | Holds |
|---|---|---|
| Blocking, a respelt name cut inside the name | 24a7330 | yes |
| Blocking, a stretch from one saying into the next | 24a7330 | **no**: only until 2 seconds after the question ended. See Blocking |
| An echo with one word misheard | 24a7330, 1eb42cb | in part: it is no yes in those 2 seconds, but the whole question misheard is asked as the person's. See Should fix |
| The run for a name of two words | 1eb42cb | yes |
| 0 characters for what never began | 24a7330 | in part: it now also says 0 for an answer that was partly heard before an edge was lost. See Should fix |
| The `println` | 24a7330 | yes |
| The name's length with numerals | 24a7330 | yes |
| Code points | 24a7330 | yes |
| The settings in `service/README.md` | 1eb42cb | yes |

### Blocking

- `service/src/main/scala/smith/domain/Echo.scala:64` — issue (blocking): the smith's question, heard
  back in one stretch with what it said next, is still a yes when that stretch is reported 2 seconds
  or more after the question ended. Both the wider match and the bare yes rule (`Meeting.scala:866`)
  rest on `spokenAt(now)`, which looks at when the report arrives and not at when the stretch began. A
  `heard` comes only after its stretch is over (V-05), so any next saying of 2 seconds or more is
  enough. Confirmed on `Meeting` and `Echo`: the question ends, a reply to Dev begins, and Carol's seat
  is reported as saying "Smith, yes or Smith, no. There are four services running…". Only the reply is
  still counted as being spoken, `Echo.is` is false, the utterance is kept as `Yes`, and Eve's earlier
  answers are opened under Carol's name. It was so at 2, 6 and 7 seconds after the question's
  end, and with "Smith, yes or Smith, no." alone when a venue is slow to report it. `EchoSuite` misses
  this because it hands `Echo.is` both sayings itself.
  It takes a venue that breaks V-06 and does not stop the smith for its own echo. That is the case
  FR-008 names, how the stand-in echoes (it tells no `speech.began`), and the case that blocked before.
  Suggestion: do not let the yes rest on a clock. In a speech venue, take only `bareAnswer` for as long
  as the person's question from the smith is open, and let more than that ask nothing. The cost is that
  "Smith, yes please" never counts there, and the smith already says which words to use. If that is too
  much, look back over the stretch as well: its length, `at` minus `began`, plus `Lingers`, for both
  rules. A length needs no agreement between the two clocks. The look back is wanted in either case,
  or such a stretch is kept as the person's words. Test it through `spokenAt`, with a second saying
  that lasts longer than `Lingers`.
  Resolved: in a speech venue only a bare yes or no answers the smith, whenever it is said, by the person's decision; more asks nothing while a question is open. The guard also looks back over the length of the stretch. A scenario and tests, red without it, c7bfde2

### Should fix

- `service/src/main/scala/smith/domain/Meeting.scala:833` — issue (non-blocking): the smith's whole
  question, heard back with a word of it wrong, becomes a question asked as the person. `doubtful` needs
  yes or no to be the first word beside the name, and the whole question begins "Carol, may Eve read".
  Confirmed with one word changed ("allowed" to "aloud"): the verdict is `Asked` and a question of
  Carol's is made, so the smith reads with her permissions and answers it. The same happens to the end
  of an answer that finished over 2 seconds ago followed by the exact question. No yes comes of either.
  FR-008 says such speech is kept as nobody's utterance, and `docs/limitations.md` says nothing of it.
  Suggestion: expected before merge, either way. Say on that page that the smith's words, heard back
  with one misheard, are kept as the person's and may be answered as their question; or, while the
  smith speaks, ask nothing for words that differ from its own by a word or two.
  Resolved: said in `docs/limitations.md`, c5cd8a2
- `service/src/main/scala/smith/domain/Meeting.scala:1201` — issue (non-blocking): `spokenCharacters`
  is 0 for an answer the meeting may have heard most of. Where an edge dies while speaking an answer,
  the next edge is given it again under a new number. If a seat joins before that one begins, only the
  new number is looked at, and it never began. Confirmed: began, edge lost, given again, a seat joins,
  and `withheld` holds `Some(0)`. Before this change it was left out, as the person decided and as
  `meetings-http.md` says. This is the wrong 0 of the first round, back by another way.
  Suggestion: store 0 only where no saying of kind `Answer` about this question ever began, and leave
  the count out otherwise. Add the case beside the one for `began`.
  Resolved: 0 only where no saying of the answer began, and left out once an edge was lost in it, also when the second saying is stopped; a test of both, c7bfde2
- `docs/limitations.md:53` — issue (non-blocking, if-minor): "from the seat of the person asked" is
  narrower than what happens. Two words of the convener's question, heard back from the seat of anybody
  with a question of their own open, are a yes to that one. Confirmed: Dev was asked alone whether to
  give the meeting an answer Carol may not read; "Smith, yes" out of the question to Carol, heard from
  Dev's seat, is Dev's yes. It starts the release of a private answer.
  Suggestion: say it on this line. Or, while a question to one person is spoken, do not take a yes to
  another's from words that are a run of it, and let them say it again once it is over.
  Resolved: the page says anybody the smith has asked something, c5cd8a2

### Nits

- `docs/limitations.md:50` — nitpick (non-blocking): the new sentence came between "three of its words"
  and "Where its name is more than one word, it is the name and two words more", so "it" now has
  nothing to refer to. Put that sentence before "While it asks something".
  Resolved: reworded, c5cd8a2
- `specs/002-meeting-in-speech/data-model.md:62` — nitpick (non-blocking): the order of rules still
  compares with one saying at a time, and has neither the joined sayings nor the bare yes rule.
  `research.md:109` describes the same first version.
  Resolved: both say what the guard does now, c5cd8a2

### Praise

- `service/src/test/scala/smith/domain/MeetingSuite.scala:526` — praise: the test tries the misheard
  question from the seat that was asked and from one that was not, and then shows that a bare yes still
  works at once and a longer one works again later. It guards the person's yes as well as the echo.

### Checks applied

General groups: correctness, design and scope, error handling, concurrency and state, security, data
(stored counts), tests, API and compatibility, documentation, commit hygiene. Skipped: performance,
dependencies, SQL migrations; nothing here touches them. Language: `pr-review-scala`; no Python
changed. Project rules: `CLAUDE.md`, the commit hook. There is no `REVIEW.md`, contributing page or
docs check, and no rule that asks for samples in several languages, so none is owed.

Tests run: `just check` 0 findings in 140 scenarios. In a copy outside the repository: `EchoSuite` and
`MeetingSuite` passed, and `HearingFeatures` passed, 8 scenarios. With the joined match, the cut
spellings, the numeral count, the bare yes rule and the known 0 all taken out, five tests of those two
suites failed, among them each test added or changed for these fixes. The cases above were confirmed by throwaway
tests of the domain rules; they were not played through a venue and an edge. Not run: the other
service suites, and those of `edge` and `stage`, which this diff does not touch.

## Fourth round

The fixes to the third round, `4a9f48b...8f7babc`.

**Verdict:** Approve with comments

This is the verdict for the whole branch, taking it that the pull request's title carries `!` and its
body a `BREAKING CHANGE:` footer. Nothing blocks any more. The first finding under Should fix is
expected before merge: the fixes brought it in. The others may be answered with a reason.

**What it does:** In a speech venue only the smith's name and a yes or a no answers it, whenever that
is said; more is kept and asks nothing while a question is open. The guard against the smith's own
voice looks back over the length of the stretch heard. The count of what was heard of an answer is
worked out from every saying of it, and left out once an edge was lost in one.

**Should it exist:** yes. The bare yes is the person's decision, and the rest answers the third round.

**Read:** the whole diff, in full. Opened outside it: `Echo`, `Addressing`; in part `Meeting`,
`VenueEndpoint`, `MeetingsEndpoint`, `Sayings`, `passing.py`, the interface, `meetings-http.md`,
`MeetingSuite`, `HearingFeatures`, `DisclosureFeatures`. The rest of the feature was not read again.

**Size:** 11 files, +131 -43, without this report. No split is needed.

**Whether each resolution holds**

| Third round | Resolution | Holds |
|---|---|---|
| Blocking, the question heard back in one stretch with what came next | c7bfde2 | yes: it is no yes, however late it is told |
| The whole question misheard becomes the person's question | c5cd8a2 | yes, said on the page; see Nits for a second way to it |
| 0 characters for an answer partly heard | c7bfde2 | **in part**: that case is right now, but an answer given again on a yes is counted twice. See Should fix |
| "From the seat of the person asked" | c5cd8a2 | yes |
| The sentence that split two others | c5cd8a2 | yes |
| The order of rules in `data-model.md` and `research.md` | c5cd8a2 | yes |

### Blocking

None.

### Should fix

- `service/src/main/scala/smith/domain/Meeting.scala:881` — issue (non-blocking): `spokenCharacters`
  is too high for an answer that was stopped twice. `heardOf` adds up every saying of the answer, also
  those from before its asker's yes, and each saying starts from the first word. Confirmed on
  `Meeting`: a seat joins and the answer stops at 35 characters; Carol says yes; it is spoken again,
  another seat joins and it stops at 30. The second `withheld` holds 65, where the code before this
  change gave 30. It can be more than the answer has. In the same way, where an edge was lost in the
  first giving, the count of the second is left out although it is known. No venue has to misbehave
  for this: two people joining late are enough.
  Suggestion: count only the sayings of the giving that was withheld, those since its own `Given.at`,
  and take the last of them and not the sum. An earlier saying within one giving is always one an edge
  was lost in, so the sum never adds anything there. Test it with a yes between the two stops.
  Resolved: only the sayings since it was last given count, and the last of them; a test with a yes between the two stops, bc51bde
- `service/src/main/scala/smith/api/VenueEndpoint.scala:197` — issue (non-blocking, if-minor): no test
  fails when the length of the stretch is not handed to `spokenAt`. With `lasted` taken out of the
  endpoint, `HearingFeatures` and `DisclosureFeatures` pass; `EchoSuite` hands `spokenAt` a length of
  its own, and no other suite of the service names `began` of an utterance. Without it a long echo is
  no yes, but is kept as the person's words against FR-008.
  Suggestion: a test that posts an utterance to the endpoint with a `began` in the time the smith was
  speaking, told more than 2 seconds after it ended, and finds nothing kept.
  Resolved: that test, red when the length is not handed on, bc51bde

### Nits

- `docs/limitations.md:53` — nitpick (non-blocking): "with one of them misheard" is not the only way.
  Where the smith's question was cut short and is heard in one stretch with what it said next, every
  word heard right, it is no run of the full words joined, and is taken as the person's too. Confirmed
  on `Echo.is`. No yes comes of it. Say "misheard, or cut short and run into what it said next".
  Resolved: said, bc51bde
- `docs/limitations.md:51` — nitpick (non-blocking): "More than that is kept and does nothing" holds
  while a question of the smith's is open to that person, or is being spoken. With none, "Smith, yes,
  what runs?" is a question and is answered, as the test at `MeetingSuite.scala:526` shows. Add
  "while it waits for an answer".
  Resolved: added, bc51bde
- `service/src/main/scala/smith/domain/Meeting.scala:878` — nitpick (non-blocking): an answer given
  while no edge had the seat was heard by nobody, but its count is now left out where it was 0, since
  the returning edge marks it `Left` with the rest. The contract allows it. A saying made after the
  edge was lost could still count 0.
  Left: nit. The contract allows the count to be left out, and the answer is still given to its asker
- `service/src/main/scala/smith/api/VenueEndpoint.scala:23` — nitpick (non-blocking): the comment lost
  its first half and reads "`at` in seats and in what was spoken, are". It no longer says that `began`
  and `at` of an utterance are the venue's clock too, and that only the time between them is used.
  Resolved: rewritten, bc51bde

### Praise

- `service/src/main/scala/smith/domain/Meeting.scala:834` — praise: the yes no longer rests on a clock
  or on the guard, so a guard that misses an echo costs a stray utterance and not a person's leave.
- `features/answering/disclosure.feature:110` — praise: the rule is a scenario in words a person would
  say, it goes through the whole service, and it goes red without the rule.

### Checks applied

General groups: correctness, design and scope, error handling, concurrency and state, security, data
(stored counts), tests, API and compatibility, documentation, commit hygiene. Skipped: performance,
dependencies, SQL migrations; nothing here touches them. Language: `pr-review-scala`; no Python
changed. Project rules: `CLAUDE.md`, the commit hook. There is no `REVIEW.md`, contributing page or
docs check, and no rule that asks for samples in several languages, so none is owed.

Tests run: `just check` 0 findings in 141 scenarios. In a copy outside the repository: `EchoSuite`,
`MeetingSuite`, `HearingFeatures` and `DisclosureFeatures` passed. With the look back, the bare yes
rule outside the question's own time, and both rules of the count taken out, six tests failed, among
them the new scenario and each test changed or added for these fixes except the one that a text
meeting still takes "Smith, yes please", which guards what was not to change. The two cases marked
confirmed were tried with throwaway tests of the domain rules, not through a venue and an edge. Not
run: the other service suites, which were being run elsewhere, and those of `edge` and `stage`, which
this diff does not touch.
