# Data model: a meeting held in speech

What this feature adds to `specs/001-meeting-in-text/data-model.md`. Everything there stands. No
event holds words, and the smith is never given sound.

## MeetingEntity: what is added

### State

| Field | What it is |
|---|---|
| `venue` | `Text`, or `Speech(address)`: the meeting's address in a speech venue the operator has listed |
| `edge` | the edge that holds the smith's seat: its id and since when; none while the edge is away |
| `away` | since when no edge has held the seat; none while one does. Set from the invitation until the first edge takes the seat |
| `cannotSit` | why the last edge that tried took no seat in the venue, and when |
| `speaking` | by number of what was said: when the edge began to speak it, how many characters were spoken, and how it ended (`Finished`, `Stopped(SeatSpoke)`, `Stopped(SeatJoined)`); kept for what was said to the meeting only |
| `answers[].withheld` | for an answer first given to the meeting and then kept from it: why (`SeatJoined`, `EdgeReturned`), when, and how many characters had been spoken |
| `seats[].voucher` | the venue's own mark of this joining of the seat, as the edge reported it |

### Events

`EdgeTook`, `EdgeLost` (released, or its hold ran out), `EdgeRefused` (the venue gave no seat),
`SeatsReported` (a whole list from the venue; it is followed by the `SeatLeft` and `SeatJoined` it
implies), `SpeakingBegan`, `SpeakingEnded`, `AnswerWithheld`, `HeardNothing` (from when to when).
`Ended` gains a reason: `ByConvener`, `LastSeatLeft`, `NoEdge`, `RemovedByVenue`.

### Rules (each is a scenario)

- **Invite to a speech venue**: refused unless the address begins with one of
  `SMITH_SPEECH_VENUES` (FR-001). `venue` is `Speech`; `away` is the time of the invitation
  (FR-001). The meeting is *wanted*: it has a speech venue, has not ended and has no `edge`.
- **Edge takes the seat**: only when `edge` is none; otherwise refused, and the second edge stops
  (FR-026). `away` and `cannotSit` are cleared when that edge reports the venue's seats, not
  before: until then the smith hears nothing, and an edge that is only trying has no seat.
- **Edge lost**: sets `away`. An answer whose speaking had begun and not ended stays as it is
  until an edge returns (FR-021).
- **No edge in time**: 5 minutes (`SMITH_EDGE_LIMIT`) after `away` was set, still away: `Ended`
  with `NoEdge`, and every leave ends as at any end (FR-002, FR-025).
- **Removed by the venue**: the edge says the venue removed it: `Ended` with `RemovedByVenue`; the
  meeting is never wanted again (FR-004).
- **Seats reported**, when an edge has taken the seat, against the seats in the meeting (FR-022):
  1. a seat in the meeting that the list holds with the same `voucher`: stays, with its subject;
  2. a seat in the meeting that the list does not hold: `SeatLeft`, with all that follows;
  3. a seat in the meeting that the list holds with another `voucher`, or with none: `SeatLeft`,
     and `SeatJoined` as a new seat with no subject;
  4. a seat in the list that is not in the meeting: `SeatJoined`, with no subject.
- **Edge returns** (an edge takes the seat when `away` was set after a first edge), after the
  seats are reported, in this order (FR-023, FR-024):
  1. `HeardNothing(from = away, to = now)`, and the smith says so to the meeting;
  2. each answer given to the meeting whose speaking had not finished, and each that was given
     while away, is decided again by `Disclosure` with who is present now: given again to the
     meeting as a new saying, or `AnswerWithheld(EdgeReturned)` and treated from then on as an
     answer given to the asker alone, with its notice and the smith's question to its asker;
  3. a notice said to the meeting while away (`alone-notice`, `unanswered`, `arrived`) is said
     again.
- **Seat joins while an answer is being spoken** (given to the meeting and its speaking not ended,
  whether it began or waits its turn; kind `Answer`): `AnswerWithheld(SeatJoined)` with the characters spoken; the smith says to the meeting
  that the rest went to the asker alone; the answer is from then on one given to the asker alone
  (FR-018). The venue stops the speech by rule V-09 and the edge sends a `stop` besides; the entity
  depends on neither.
- **Heard**, before the rules of the meeting held in text:
  0. in a speech venue, while `speaking` has a saying that began and ended less than 2 seconds ago
     or not at all, and the words heard are a run of that saying's words, or of all such
     sayings' words one after the other: nothing is kept (FR-008). The 2 seconds are counted from
     when the stretch began. The first and last words may be parts of words, and the name counts in
     every spelling it is heard in. The comparison is made by the endpoint, which reads the saying's words; the entity
     is told only that it was an echo, and keeps nothing.
     What this lets by is no yes either: with a question of the smith's open, only its name and a
     yes or a no, with no other word, answers it (FR-012); more is kept and asks nothing.
  1. words that are empty with `unclear`: kept as an utterance of kind `Unclear`, with no words; no
     reply and no question (FR-009).
  2. a seat the venue did not name: kept under the reserved seat `unnamed`, which has no subject,
     is never claimed and is not a seat in the meeting (FR-005).
  3. then as in text, on words made plain first: lower case, no punctuation, numerals as words.
     A claim code and a yes are matched whole on the plain words and never by likeness (FR-011,
     FR-012).
- **Claim proved in a speech venue**: the smith says to the meeting whose words the seat's now are
  (FR-010).
- **How a saying to one seat is said in a speech venue**: `how-to-claim` is said to the meeting.
  Everything else said to one seat is not spoken; its person reads it signed in (FR-013).
- **Reading notice**: 2.5 seconds (`SMITH_READING_AFTER`) after a question was asked in a speech
  venue and is still `Asked`, the smith says once to the meeting that it is reading (FR-015).

## EdgeHold (key value, id: the meeting)

`edge`, `until`. The edge renews it every 2 seconds; it lives 6 (`SMITH_EDGE_HOLD`). Renewals are
not events. `EdgeWatch`, a timer, looks at the holds of meetings that have an `edge` and tells the
meeting `EdgeLost` when one has run out. A renewal by any edge but the holder is refused, and that
edge stops.

## UtteranceWords: what is added

`kind` may be `Unclear`. `words` are the words the venue heard.

## SaidWords: what is added

`kind` gains `Reading`, `HeardNothing`, `Claimed`, `RestAlone`. `marked`: the words with the smith's marks. `spoken`: the
characters spoken and how it ended, copied from the meeting when the edge reports it, so a reply
reads whole with how much of it was spoken (FR-017).

## Timers

| Timer | Fires | Does |
|---|---|---|
| `EdgeWatch` | every 2 seconds, one for each meeting in a speech venue until it ends | `EdgeLost` for a hold that ran out; ends the meeting with `NoEdge` when it has been away for `SMITH_EDGE_LIMIT` |
| `ReadingNotice` | `SMITH_READING_AFTER` after a question in a speech venue | says that the smith is reading, if still `Asked` |

They are kept where the meetings are, so a restart loses none. `Waker` calls the workflow that gives
again what was not spoken (`Returning`), as the trap of 2026-12-25 says of any workflow.

## Marks

`Marks.mark(words, names)`: a pure function of a saying's words and the names its answer is about
(the projects, services and operations of its basis). It escapes the words first, so nothing in
them is a mark, and then adds: a pause between sentences; stress on a name from `names`; `say-as
characters` on an id such as "o-17"; `say-as time` and `date` on what the smith itself formatted.
`Marks.plain(marked)` takes them away again and is `words`, which a test holds for every saying
(FR-034, SC-009). The model is never asked for marks and never shown them.

## The edge (a process; holds nothing)

It has no stored state at all. In memory, for the one meeting it holds: its own id, the stream to
the venue, the `said` stream from the service, and the frames passing through at that moment. It
writes no file. When it stops, all of that is gone.

| It knows | From |
|---|---|
| which meeting to take, and its address | `GET /venue/wanted` |
| what admits the smith to that venue | its own settings: a key, never a meeting's state |
| which seats are there, and since when | the venue's `hello`, at that moment |
| from which number to speak | the answer to taking the seat |
| what to speak | the `said` stream, `to: "meeting"` only |

It never knows a person, a claim, a claim code, a leave, an answer given to the asker alone, or
what any earlier utterance was.

The one thing it does unasked is send the venue a `stop` when a seat speaks or joins.

## Settings

| Variable | Where | Default | Meaning |
|---|---|---|---|
| `SMITH_EDGE_LIMIT` | service | `5m` | how long a meeting waits for an edge |
| `SMITH_EDGE_HOLD` | service | `6s` | how long a hold lives without renewal |
| `SMITH_READING_AFTER` | service | `2500ms` | when the smith says it is reading |
| `SMITH_HEARD_AS` | service | the value of `SMITH_NAME` | other spellings the smith's name is heard as, comma separated |
| `SMITH_URL`, `SMITH_VENUE_KEY` | edge | none, required | the service, and what admits a venue |
| `SMITH_SPEECH_VENUES` | service, edge | none | the speech venues a convener may name: address prefixes, comma separated |
| `SMITH_SPEECH_VENUE_KEY` | edge | none, required | what admits the smith to the venue; a secret |
| `SMITH_WAIT_FOR_SEAT` | edge | `5s` | how long the venue holds the smith's speech for a seat that is speaking |
