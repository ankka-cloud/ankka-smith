# Contract: the interface between a speech venue and the smith

`ankka.venue.v1`. What a speech venue offers a participant that is not a person, and what the
smith's edge keeps on its side. The venue is a conferencing system of the ankka family that is not
built yet; this page is what it is built against, and `smith-stage check-venue` checks a venue
against it rule by rule. The stage's stand-in venue keeps it.

The venue hears and speaks. Nothing here carries sound, and nothing here tells the venue about a
person, a claim, a leave, a basis or an answer given to the asker alone.

## The stream

One WebSocket for one participant in one meeting, opened by the edge:

```text
GET <the meeting's address>/participant
Sec-WebSocket-Protocol: ankka.venue.v1
Authorization: Bearer <what the venue gave the installation's operator for the smith>
```

Every frame is a text frame holding one JSON object with a `type`. Times are RFC 3339, by the
venue's clock. The edge's first frame is `join`; the venue's first is `hello` or `refused`.

## What the smith tells the venue

| `type` | Fields | Meaning |
|---|---|---|
| `join` | `name`, `participant` | take a seat under this name. `participant` is the edge's own id, new for each edge |
| `speak` | `speech`, `words`, `marked`, `wait` | speak this in the meeting. `speech` is an id that names it for ever. `words` is the plain text. `marked` is the same text with marks (below). `wait` is how many seconds to hold it while a seat is speaking |
| `stop` | `speech` | stop speaking it, or never begin |
| `leave` | | the smith leaves the meeting |

## What the venue tells the smith

| `type` | Fields | Meaning |
|---|---|---|
| `hello` | `meeting`, `seat`, `seats: [{seat, name, since}]`, `speaking: [seat]`, `language` | the smith has a seat, `seat`. `seats` is every other seat in the meeting now and since when each has been there without leaving |
| `refused` | `why` | no seat: `held` (the smith already has one here), `closed` (the meeting is over or not found), `not-admitted`. The stream closes |
| `seat.joined` | `seat`, `name`, `since` | |
| `seat.left` | `seat`, `at` | |
| `speech.began` | `seat`, `at` | that seat began to speak |
| `speech.ended` | `seat`, `at` | it stopped |
| `heard` | `utterance`, `seat`, `words`, `unclear`, `began`, `ended` | the words of one stretch of one seat's speech, at most 4,000 characters: a longer stretch is told as several `heard`, each with an `utterance` of its own. `seat` is `null` when the venue cannot say whose it was. `unclear: true` with empty `words` when it could not make the speech out |
| `spoken` | `speech`, `state`, `characters`, `why?`, `at` | how far a `speak` has got. `state` is `began`, `finished`, `stopped` or `refused`. `characters` counts the characters of `words` already spoken. `why` with `stopped`: `seat-spoke`, `seat-joined`, `asked`, `left`; with `refused`: `marks`, `again` |
| `removed` | `why` | the venue removed the smith. The stream closes and the smith does not come back |
| `closed` | | the meeting is over at the venue. The stream closes |

## Marks

`marked` is `words` with marks, written as these elements and no others:

| Mark | Says |
|---|---|
| `<speak>…</speak>` | the whole; always the outermost |
| `<break time="300ms"/>` | a pause, at most 2 seconds |
| `<emphasis level="moderate">…</emphasis>` | stress; `reduced`, `moderate` or `strong` |
| `<say-as interpret-as="characters">…</say-as>` | how what is inside is read: `characters`, `cardinal`, `ordinal`, `date`, `time` |
| `<sub alias="orders version two">orders-v2</sub>` | read what is inside as the alias |

With every mark taken away, and `&amp;`, `&lt;`, `&gt;` read back, `marked` is `words`, character
for character. A venue speaks what it can of the marks, ignores the rest, and never says a mark
as words.

## The rules a venue keeps

Each has a check of the same number in `smith-stage check-venue`.

| Rule | |
|---|---|
| V-01 | Every joining of a seat has an id of its own, never used again in any meeting. A participant that leaves and returns has a new one. |
| V-02 | `hello` comes first and lists every other seat with its `since`; every later change is a `seat.joined` or `seat.left`, in the order it happened. The smith's own seat is in neither. |
| V-03 | Nothing from before the smith's `hello` is told: no earlier `heard`, no earlier speech. |
| V-04 | A `heard` names the seat whose speech it was, or `null`. Seats that speak at once give one `heard` each. |
| V-05 | A stretch of speech is told as `speech.began`, then `speech.ended`, then its `heard`. `speech.began` comes within 300 ms of the seat beginning. |
| V-06 | The smith's own speech is never told as `heard` of any seat. |
| V-07 | A `speak` does not begin while a seat is speaking, for at most `wait` seconds; then it begins, and `spoken` `began` is told. |
| V-08 | When a seat begins to speak while the smith is being spoken, the venue stops the smith within 500 ms and tells `spoken` `stopped`, `seat-spoke`, with the characters spoken. |
| V-09 | When a seat joins while the smith is being spoken, the venue stops the smith at once and tells `seat.joined`, then `spoken` `stopped`, `seat-joined`. |
| V-10 | A `stop` stops that speech, or keeps it from beginning: `spoken` `stopped`, `asked`. |
| V-11 | A `speech` id is spoken at most once in a meeting, whichever stream it came on. Sent again it is answered `spoken` `refused`, `again`. |
| V-12 | Speeches are spoken in the order they were sent, one at a time. |
| V-13 | A `speak` whose `marked` holds another element, or is not `words` once its marks are taken away, is not spoken: `spoken` `refused`, `marks`. |
| V-14 | When the smith's stream ends for any reason its seat leaves, what was being spoken stops and what was waiting is dropped. |
| V-15 | The smith has at most one seat in a meeting: a second `join` is `refused`, `held`. |
| V-16 | A binary frame is never sent, and one received closes the stream with status 1003. |
| V-17 | After `removed`, a `join` to that meeting is `refused`, `not-admitted`. |

## What the edge keeps

- It joins only after the smith's service gave it the meeting's seat (`edge-http.md`), and leaves
  when the service says the hold is another's.
- It sends `stop` for the speech in progress when it is told `speech.began` or `seat.joined`,
  whether or not the venue has stopped already.
- It also sends `stop` for every answer it has sent that has not begun, when it is told
  `seat.joined`: an answer that waits its turn was given to who was in the meeting before.
- It closes the stream with status 1003 on a binary frame, and tells the service nothing of it.
- It sends a `speak` only for what the service said to the meeting, with the `speech` id the
  service gave, and passes every `spoken` back.
- It answers WebSocket pings; a stream silent for 30 seconds is taken as ended.

## Not here yet

The smith's picture, the surface shown in the meeting, speaking to one seat only, and words as
they are still being heard. Each is a later version of this interface.
