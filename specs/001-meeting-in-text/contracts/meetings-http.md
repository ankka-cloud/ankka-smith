# Contract: what a signed-in person calls

`MeetingsEndpoint`, under `/meetings`. Every route admits a person's own token from the
installation's issuer and refuses a service acting for a person, `403`. The caller is the token's
subject. Bodies are JSON. A refusal is a problem with a `detail` of one line: what was refused and
what to do.

| Route | Who | Does | Refuses |
|---|---|---|---|
| `POST /meetings` | anyone signed in | invites the smith. Body `{venue: "text", addressing?}`. Answers `201` `{id, convener, addressing}` | `401` not signed in; `400` a venue or a way of addressing it does not know |
| `GET /meetings/{id}` | the convener, or a person who is or was present | `{id, convener, addressing, ended?: {at, why}, seats: [{seat, name, claimed, yours}]}` (`ended` was a time until spec 002) | `404` to anyone else |
| `PUT /meetings/{id}/addressing` | the convener | `{addressing}` → `204` | `403` not the convener; `409` ended |
| `POST /meetings/{id}/end` | the convener | `204`, and again once ended | `403` |
| `DELETE /meetings/{id}` | the convener | removes an ended meeting: `204` | `403`; `409` not ended |
| `POST /meetings/{id}/claims` | anyone signed in | starts a claim: `201` `{claim, leaveCode, leaveAddress?, openUntil}` | `409` ended; `503` no leave can be asked for, with the installation's reason |
| `GET /meetings/{id}/claims/{claim}` | the claim's person | `{state, claimCode?, codeUntil?}`. `state` is `leave-asked`, `code-given`, `proved`, `refused` or `ran-out`. The claim code is in the first answer after the leave is given, and in none after it | `404` to anyone else |
| `GET /meetings/{id}/record?after=` | a person who is or was present | utterances, answers given to the meeting and what the smith said to it, in order, while the caller was present; and what came before, once the convener's yes opened it. A taken-back utterance has no `words` | `404` to anyone else |
| `POST /meetings/{id}/words/take-back` | a person who is or was present | removes the words of the caller's own utterances: `204` | `404` |
| `GET /meetings/{id}/answers/mine` | the caller | the answers given to the caller alone, each with its basis, its askings and the smith's open question about it | |
| `GET /meetings/{id}/answers/{answer}` | its asker; or, for an answer given to the meeting, whoever may read it in the record | the answer, its basis and its askings | `404` to anyone else |
| `GET /meetings/{id}/surface`, `…/surface/stream?after=` | a person who is present | the meeting's `Surface`; the stream as ankka-surface's `row` events | `404` |
| `GET /meetings/{id}/surface/mine`, `…/stream?after=` | the caller | the caller's own `Surface` | |

The meeting's surface is at rest, shape `presence` and about nothing, for a person who was not
present for the answer it shows and has not been let read it, unless an answer they may read was
about the same thing. Its `version` is then one less than the surface's, so that a stream reopened
with it misses nothing. A person's stream ends when they are no longer present.

Nothing here steers a surface. ankka-surface's own routes are mounted and admit nobody: a move
is answered `403`.

An answer:

```json
{
  "answer": "q-7", "question": "u-41", "asker": "3f1c…",
  "text": "orders and stock are both running; orders since 09:12.",
  "given": "to-the-meeting",
  "basis": [
    {"kind": "platform", "what": "GET /services/shop", "as": "3f1c…", "at": "…", "outcome": "answered"}
  ],
  "askings": [
    {"about": "9a02…", "of": "GET /services/shop", "how": "readers", "mayRead": "yes", "at": "…"}
  ]
}
```

`given` is `to-the-meeting`, `to-the-asker-alone` or `to-the-meeting-on-yes`; the last carries
`yes: {by, at, couldNotRead: […]}`.
