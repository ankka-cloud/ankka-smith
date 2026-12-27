# Research: a meeting held in speech

## Decided by the person

### R-01 The venue is a conferencing system of the ankka family, not built yet

- **Decision**: the smith joins no existing meeting product. A speech venue is a system the family
  will build; this feature builds the smith's side, writes the interface down
  (`contracts/venue-interface.md`) and supplies a stand-in.
- **How it was reached**: the spec first named Google Meet. Research on 2026-12-27 found:
  - Google's release notes mark the Meet Media API deprecated, its endpoints turned off on
    2027-01-15; it never left developer preview. The REST and Workspace Events APIs carry no live
    sound.
  - Every remaining way in is a browser that imitates a person: a hosted one (Recall.ai: each
    participant's sound apart, but speaking in real time only through a rendered page with a camera
    that cannot be off, and participant ids that do not survive a rejoin), a self-hosted one
    (Attendee, Vexa), or one's own. Each is fragile, and none lets the smith keep its rules in the
    venue's own terms: who is speaking, which joining of a seat this is, stopping when someone
    arrives.
- **Alternatives turned down by the person**: the three above.

### R-02 The venue hears and speaks; the smith is given words and gives marked words

- **Decision**: turning sound into words and words into sound happens in the venue. The interface
  carries words, who is speaking, seats, and how far the smith's speech has got. No sound reaches
  this repository.
- **A note for the venue's project**: the person's first choice of services is Deepgram for hearing
  and ElevenLabs for speaking. Recorded in `notes/sibling-requests.md` with the contract; nothing
  here depends on it.

### R-03 The edge is a thin process

- **Decision**: `edge/`, Python: one process holds the stream to the venue for one meeting and
  passes it to and from the service. Any number run; one is stopped and another takes over.
- **Alternative turned down**: the venue talking to the service directly, with no process between.

### R-04 The other answers of specify and clarify

A claimed seat is its person's alone and no voice is recognised; the stage plays speech in a
stand-in venue of its own; the words of a seat never claimed are kept as in text; another edge
takes over by itself; eight glossary terms stand (speech venue, edge, away, hear, speak, sound,
marks, interface). Each is under `## Clarifications` in the spec.

## Decided here

### R-05 One stream, opened by the edge

- **Decision**: one WebSocket per meeting, opened by the edge to the meeting's address, JSON text
  frames, subprotocol `ankka.venue.v1`.
- **Why**: the two directions are tied in time (a seat speaks, the smith's speech stops), which two
  one-way channels would let drift. The edge opens it because the edge is the part that comes and
  goes: a venue that had to find the smith could not tell an edge that died from a smith that left.
- **Alternatives**: the venue calling `VenueEndpoint` as the text venue does (no place for "stop
  now", and every venue would have to hold the smith's key); gRPC (the family's services speak
  HTTP and JSON, and a browser-side venue may want the same stream).

### R-06 The venue takes the turn; the smith's side only asks it to stop

- **Decision**: the contract has the venue hold the smith's speech while a seat speaks (V-07) and
  stop it when a seat speaks or joins (V-08, V-09). The edge sends a `stop` besides. The service
  decides what follows, and does not rest on either having happened.
- **Why**: the venue alone knows, to the tenth of a second, when sound starts. A stop decided in
  the service would cross two processes and several views (the trap of 2026-12-25: each is up to
  300 ms behind). SC-006 is measured at the edge: `speech.began` in, `stop` out.
- **FR-018 does not rest on the venue**: when the service is told a seat joined while an answer's
  speaking has begun and not ended, it withholds the answer whatever the venue did.

### R-07 Marks are a small set of SSML's elements, made by a pure function

- **Decision**: `speak`, `break`, `emphasis`, `say-as`, `sub`. `Marks.mark` escapes the words and
  then adds marks from rules: sentence pauses, stress on names that are in the answer's basis, ids
  read as characters, the smith's own times and dates. `Marks.plain(Marks.mark(w, n)) == w` for
  every `w`.
- **Why**: SSML is what speaking services already take, wholly or in part, so the venue has little
  to translate; a subset keeps "a venue ignores what it cannot speak" small. A pure function keeps
  the principle that speech is content: the model writes words, never marks, and a record's
  `<break/>` is escaped before any mark is added. V-13 has the venue refuse a `speak` whose marks
  hide or add words, so a mistake here is caught on the other side too.
- **Alternatives**: asking the model for marked text (content could then steer how, and whether,
  words are spoken); a notation of our own (every venue would have to translate it).

### R-08 Holding the seat: one entity decides, a key value entity keeps time

- **Decision**: `MeetingEntity` has `edge`. `EdgeTook` is refused when it is set. Renewals go to
  `EdgeHold`, a key value entity, every 2 seconds; a hold lives 6. `EdgeWatch`, a timer, turns a
  hold that ran out into `EdgeLost`. Edges find work by `GET /venue/wanted`, a wait of at most 10
  seconds under the gateway's 15.
- **Why**: one writer decides who holds the seat, so two edges cannot both be told yes. Renewals
  as events would put a line in the journal every 2 seconds of every meeting. 6 seconds without an
  edge, the take, the join and the `hello` fit inside SC-005's 30.
- **"By itself"**: nothing starts processes. Edges are run as several copies by whatever runs
  them; a copy with no meeting waits on `wanted`; a meeting whose edge is lost is wanted again and
  the next copy takes it. A copy that dies is started again by its runner, and waits.
- **Alternative**: the service starting an edge (it cannot start a process, and should not be able
  to).

### R-09 A seat keeps its claim when the venue vouches for it

- **Decision**: the edge reports every seat of the venue's `hello` with a voucher, the seat's id
  and its `since`. The service keeps a claimed seat only when a seat with that voucher is in the
  list. By V-01 a participant who left and came back has another id.
- **Why**: the edge holds nothing, so it cannot say who stayed; the venue can, and the service
  compares. A venue that was itself restarted has new ids for everyone, and everyone claims again:
  the safe side.

### R-10 What the smith says is not heard back

- **Decision**: `VenueEndpoint`, before `Act.Hear`, reads the words of the saying the meeting
  marks as being spoken, or ended less than 2 seconds ago, and keeps nothing when the plain words
  heard are a run of at least 3 of its words, or all of it.
- **Why**: V-06 asks the venue not to tell the smith its own speech, and FR-008 says the smith
  must not rest on that: a yes question that the venue heard back from a seat would otherwise be a
  yes. The words are in `SaidWords`, not the entity, so the endpoint compares.
- **Cost**: a person who repeats three of the smith's words while it speaks is not heard. Named in
  the limitations.

### R-11 Words are made plain before a rule reads them

- **Decision**: lower case, punctuation dropped, numerals written as words, the smith's name
  matched against `SMITH_HEARD_AS`. A claim code and a yes are matched whole on the plain words.
  `claim-words.txt` loses every word that sounds like another in it or like a number, and the task
  that does it lists what was removed; the list stays at 2,048 or the code gains a word.
- **Why**: a hearing service writes "Smith," or "smyth" or "3"; a rule that reads typed text would
  miss them. FR-011 forbids likeness for the code, so the fix is in the words chosen, not in the
  match.

### R-12 What is said to one seat, in a venue that cannot whisper

- **Decision**: in a speech venue `how-to-claim` is said to the meeting. Everything else said to
  one seat is not spoken and is read signed in: `answers/mine` and the record.
- **Why**: an unidentified seat has no other way to be told how to claim; it says nothing private.
  The rest is about an answer for the asker alone.

### R-13 The reading notice is a timer

- **Decision**: `ReadingNotice`, set when a question is asked in a speech venue, says "reading"
  once if the question is still `Asked` after `SMITH_READING_AFTER`. `Waker` calls it after a
  restart.
- **Alternative**: a step of `QuestionWorkflow` (its steps run one at a time; the notice must be
  said while `answer` runs).

### R-14 The stand-in venue has no sound, and time that passes

- **Decision**: `smith-stage speech-venue` keeps the interface, takes a seat's speech as words
  with how long it lasts and how it is heard, and speaks the smith's words at a rate of characters
  a second. It can be started keeping every rule but one.
- **Why**: the rules of this feature are about time and order: at once, part way, while speaking.
  A venue that spoke instantly would let every such check pass while the thing was false. Breaking
  one rule on purpose is how `check-venue` is shown to see (SC-004).

### R-15 How the scenarios run

- **Decision**: every scenario this feature adds is run by a `GherkinSuite` against the whole:
  the service the kit started, `smith-stage speech-venue`, and two `smith-edge` processes
  (`SpeechFixture`). No step calls `VenueEndpoint` in the edge's place.
- **Why**: a step that played the edge would pass with no edge. The cost is three processes a
  suite, started once a suite.
- **What it does not show**: anything about a venue that carries sound. No such venue exists; the
  limitations say so, and say that `check-venue` is what the venue's project runs.

### R-16 The build

`edge/` uses `uv`, `ruff` and `pytest` as `stage/` does; dependencies `httpx` and `websockets`.
`stage/` gains `websockets`. `just edge` runs the edge's tests; CI gains a job on `edge/**`. The
edge's image is built from `edge/Dockerfile`, runs with a read-only file system and no volume.

## Verify at implementation

1. That an ankka endpoint can hold `GET /venue/wanted` for 10 seconds without holding a thread
   (the `sseEvents` route does; a plain route may need the same means), or else `wanted` is a
   stream.
2. That a timer every 2 seconds (`EdgeWatch`) is within what ankka's timers are for; if not, the
   hold's lapse is found by the next `wanted` call and by a timer of 6 seconds set at each take.
3. How the edge is run on an installation: as an ankka service of the `web` kind if such a
   process may serve nothing and only call out, else as a container beside it that reaches the
   service through its exposed hostname. Either way it has `SMITH_VENUE_KEY` and no leave.
4. That `SaidRows` reaches the edge within 1 second of an answer being given (SC-001's 4 seconds
   includes it), with the refresh interval the service already sets.
5. That a person's display name is known where `Claimed` is said, or the smith says the seat's
   name only.
6. Every sample in ankka's docs used for timers and key value entities, at the pinned version.

## Found during implementation

Nothing yet.

## Design finished

2026-12-27: analyze reported nothing above LOW.
