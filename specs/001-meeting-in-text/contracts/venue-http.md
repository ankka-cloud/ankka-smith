# Contract: what a venue calls

`VenueEndpoint`, under `/venue`. A venue is admitted by `Authorization: Bearer <SMITH_VENUE_KEY>`
and by nothing else; a person's token is refused here. The text venue is the first venue. A later
edge speaks the same contract.

A venue is trusted to say which seat said what, and when a seat joined and left. It is told only
what the smith says to the meeting or to one seat. It is never told an answer given to the asker
alone, who a seat's person is, or what a question was about when its answer went to the asker
alone.

| Route | Body | Does | Refuses |
|---|---|---|---|
| `PUT /venue/meetings/{id}/seats/{seat}` | `{name}` | a seat joined. `seat` is the venue's id for this joining, never used again | `404` no such meeting; `409` ended, or a seat id used before |
| `DELETE /venue/meetings/{id}/seats/{seat}` | | the seat left: `204`, and again | `404` |
| `POST /venue/meetings/{id}/utterances` | `{utterance, seat, at, words}` | what a seat said. `utterance` is the venue's id; a repeat is answered as the first was. Answers `202` | `404`; `409` ended, or a seat not in the meeting; `400` more than 4,000 characters of words |
| `GET /venue/meetings/{id}/said?after=N` | | server-sent events of what the smith says, numbered from 1; reopened with the last number received | `404` |
| `GET /venue/meetings/{id}` | | `{ended?, seats: [{seat, name}]}` | `404` |

An event of `said`:

```json
{"number": 12, "to": "meeting", "kind": "answer", "words": "orders and stock are both running.", "replyTo": "u-41", "at": "…"}
```

`to` is `"meeting"` or `{"seat": "s-3"}`; a venue shows the second to that seat alone. `replyTo`
is the utterance it replies to, where there is one. `kind` is one of `arrival`, `how-to-claim`,
`answer`, `alone-notice`, `arrived`, `changes`, `unanswered`.

A venue gives a seat what was said from the moment it joined and nothing before. It ends a seat
whose connection is gone.

A claim code claims its seat only when it is said in an utterance of at most 12 words. Said in a longer
one it claims nothing, its claim is refused, and the person starts another.

A seat's id is not a secret: a person present reads the ids of all. A venue lets nobody speak from a
seat by its id alone.

The words of an utterance that is a claim code are not kept, and the smith says nothing that
repeats them.
