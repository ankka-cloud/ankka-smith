# Contract: what a signed-in person calls, in a meeting held in speech

Additions to `specs/001-meeting-in-text/contracts/meetings-http.md`. Every route there stands and
admits whom it admitted.

| Route | What is added |
|---|---|
| `POST /meetings` | Body `{venue: "speech", at: "<the meeting's address in the venue>", addressing?}`. `400` when `at` is missing or is in no venue of `SMITH_SPEECH_VENUES`, with which venues may be named. `{venue: "text"}` is as before |
| `GET /meetings/{id}` | gains `venue: {kind, at?}`; `edge: {holds: true}` or `{away: {since, until}}`, where `until` is when the meeting ends if no edge returns; `cannotSit: {why, at}` when the venue gave the smith no seat; and `ended`, which was a time, is `{at, why}` in every meeting: `why` is `by-convener`, `last-seat-left`, `no-edge` or `removed-by-venue`, and is left out of one that ended before this feature. This is how the convener is told why the smith took no seat |
| `GET /meetings/{id}/record` | an utterance that could not be made out is a row with `unclear: true` and no `words`. What the smith said gains `spoken: {characters, ended}` where it was spoken in part; `characters` is left out where the edge was lost while it was spoken, since nobody could tell how much was. The caller's own rows are the words the smith heard them say. It also holds what the smith said to the caller's own seat alone, which in a speech venue is not spoken |
| `GET /meetings/{id}/answers/{answer}` | `given` may be `to-the-asker-alone` with `withheld: {why, at, spokenCharacters}`: an answer that began to be spoken to the meeting and was kept from it. `spokenCharacters` is left out where it is not known, as in the record. `why` is `seat-joined` or `edge-returned` |

Nothing a person calls takes or gives sound. Ending the meeting, the way of addressing, taking
back and removing are as in text, signed in: nothing said in speech does any of them.
