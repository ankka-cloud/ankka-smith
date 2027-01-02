# Data model: a meeting held in text

Every name is a glossary term or a field of one. A subject is a person's `sub` at the
installation's issuer. No event holds words.

## MeetingEntity (event sourced, id: the meeting's id)

### State

| Field | What it is |
|---|---|
| `id`, `venue` | the meeting, and the venue it takes place in (`text`) |
| `convener` | the subject whose invitation this was |
| `addressing` | `ByName`, `ByNameAndFollowUps` or `ByJudgement` |
| `seats` | by seat id: the name the venue shows, when it joined, when it left, the subject that claimed it |
| `claims` | by claim id: subject, the leave's code, the leave once given, the claim code's hash, when the code was given, state |
| `leaves` | by subject: the leave that person gave for this meeting |
| `presence` | by subject: the intervals during which a seat of theirs was in the meeting |
| `utterances` | in order: id, seat, subject once known, time, kind (`Said`, `ClaimCode`, `Yes`, `No`) |
| `questions` | by id: its utterance, asker, state (`Asked`, `Answered`, `Unanswered`) |
| `answers` | by id: its question, how it was given, when, and the yes it was given on |
| `asked` | the smith's open questions to a person: kind (`GiveToMeeting`, `ReadEarlier`), what it is about, who was named in it, when asked |
| `earlier` | by subject: whether the convener's yes opened what they were not present for, with that yes |
| `said` | in order: number, to whom (the meeting, or a seat), the id of its words |
| `lastReply` | to which subject, about which utterance, when |
| `ended`, `removed` | times |

### Events

`Invited`, `AddressingSet`, `SeatJoined`, `SeatLeft`, `ClaimStarted`, `LeaveGiven`,
`ClaimCodeGiven`, `ClaimProved`, `ClaimRefused`, `ClaimRanOut`, `Heard`, `QuestionAsked`,
`QuestionUnanswered`, `AnswerGiven`, `YesAsked`, `YesSaid`, `NoSaid`, `AskLapsed`,
`EarlierOpened`, `SmithSaid`, `LeaveEnded`, `Ended`, `Removed`.

### Rules (each is a scenario)

- **Invite**: only once; the convener is the caller's subject; `addressing` is `ByName` unless
  given (FR-001, FR-009).
- **End, set addressing, remove**: the caller's subject is the convener's, and for an utterance
  the seat is one the convener has claimed (FR-003, FR-007, FR-009). Remove needs `ended`.
- **Seat joined**: a seat id is new each time a seat joins. A seat that returns is a new seat with
  no subject (FR-008).
- **Seat left**: closes the presence of its subject when it was their last seat; ends the meeting
  when it was the last seat (FR-003, FR-008).
- **Claim**: `Started` → `LeaveGiven` → `CodeGiven` → `Proved`. `Refused` when the leave was given
  by another subject, or the code is said from a seat that has a subject. `RanOut` 5 minutes after
  the code was given (FR-005, FR-006).
- **Heard**, in this order:
  1. after `ended`: nothing is kept (FR-003);
  2. the words match the hash of an open claim code: the seat becomes that subject's, the
     utterance is kept as `ClaimCode` with no words, earlier utterances of that seat take the
     subject (FR-005, FR-006, FR-024);
  3. the seat has a subject with an open question of the smith's, the words name the smith and
     the first other word is "yes" or "no": `YesSaid` or `NoSaid` (FR-033, FR-035);
  4. otherwise `Said`, and the reply says whether the smith is addressed by name, is a candidate
     follow-up, or must be judged (FR-010).
- **A claim code** is 4 words from a list of 1,401, drawn with a secure random source: 41.8 bits,
  one use, 5 minutes (FR-006). Only its hash is stored.
- **Presence at a moment**: the subjects with a seat in the meeting, and whether any seat in the
  meeting has no subject (FR-018).

## UtteranceWords (key value, id: meeting and utterance)

`words: Option[String]`, `seat`, `at`, `takenBack`. Taken back: `words = None`, and a venue that
sends the utterance again does not bring them back. Removed with the
meeting: deleted. A `ClaimCode` utterance never has one.

## AnswerEntity (key value, id: meeting and question)

| Field | What it is |
|---|---|
| `question`, `asker` | |
| `text` | what the smith answers |
| `basis` | readings, in the order made; one of the list of projects keeps their ids, to be asked about |
| `askings` | who was asked about, of what, how, and the answer |
| `about` | a project, a service, or the answer itself: what the surface is steered to |
| `context` | the questions whose answers the model was shown with this one |

How it was given is in the meeting's `answers`: `ToMeeting`, `ToAskerAlone`, or `ToMeetingOnYes`
with who could not read it then. Whether an answer in `context` is private to somebody is judged
when this one is given, and one that is keeps this one with its asker.

A **reading**: `kind` (`Platform` or `Operation`), `what` (the path, and for an operation its
service and name), `as` (subject), `leave`, `at`, `outcome` (`Answered`, `Refused`, `Failed`).
It holds no content of what was read.

An **asking**: `about` (subject), `of` (the reading asked about), `how` (`Readers` or `Head`),
`under` (whose leave), `mayRead` (`Yes`, `No`, `CannotSay`), `at`.

## SaidWords (key value, id: meeting and number)

`words`, `to` (the meeting or a seat), `kind` (`Arrival`, `HowToClaim`, `Answer`, `AloneNotice`,
`Arrived`, `Changes`, `Unanswered`, and `NotReleased`, which a venue is told as `unanswered`), `at`. Removed with the meeting.

## Views

| View | Rows from | Read by |
|---|---|---|
| `UtteranceRows` | `UtteranceWords`, by meeting and time | the record; the context of a question |
| `AnswerRows` | `AnswerEntity`, by meeting, by asker | the record; an asker's own answers |
| `SaidRows` | `SaidWords`, by meeting and number | the venue's stream |

## QuestionWorkflow (id: meeting and question)

State: which utterance to work on, why it is unanswered, whether it has ended; never words. Steps
`judge` (only when the name was not said), `answer`, `give`, `unanswered`. The question is
`Unanswered` when the limit of an answer, counted from the utterance, passes or the smith was restarted (`NoTime`), when
something it needs did not work (`DidNotWork`), when the asker left and nothing read answers
(`AskerLeft`), when everything to be read failed (`ReadingsFailed`), when nothing could be read
(`NothingReadable`), and when a change was asked for
(`AsksForChange`) (FR-016, FR-038). `ReleaseWorkflow` gives an answer to the meeting on its asker's
yes, and tells the asker when it could not. The `Waker` timer calls both after a restart.

## The surface

A `Surface` of ankka-surface, by the meeting's id, owner the meeting; and one by
`person/<subject>`. A move sets `shape` and `anchor {kind, id}`.

## Settings

| Variable | Default | Meaning |
|---|---|---|
| `SMITH_NAME` | `smith` | the name that addresses it |
| `SMITH_ANSWER_LIMIT` | `60s` | the limit of an answer |
| `SMITH_ASK_LIMIT` | `5m` | how long a question of the smith's stays open |
| `SMITH_MODEL` | `claude-sonnet-5-6` | the model; `scripted` in tests only |
| `SMITH_VENUE_KEY` | none, required | what admits a venue; a project secret |
| `ANTHROPIC_API_KEY` | none, required unless scripted | a project secret |
