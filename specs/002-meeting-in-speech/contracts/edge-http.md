# Contract: what an edge calls

Additions to `specs/001-meeting-in-text/contracts/venue-http.md`, on the same `VenueEndpoint`
under `/venue`, admitted by the same `Authorization: Bearer <SMITH_VENUE_KEY>`. Every route there
stands. An edge passes on what a speech venue tells it (`venue-interface.md`): it is trusted to say
which seat words came from, as any venue is, and with nothing else.

An edge serves one meeting at a time. Any number of edges may run; each asks for a meeting that is
wanted, and only one is given a meeting's seat.

## Finding and holding a meeting

| Route | Body | Does | Refuses |
|---|---|---|---|
| `GET /venue/wanted?wait=10` | | the meetings in a speech venue that have not ended and that no edge holds: `[{meeting, address, name, since}]`. Waits up to `wait` seconds for one, then answers `[]`. `name` is the name the smith's seat carries | |
| `POST /venue/meetings/{id}/edge` | `{edge}` | takes the smith's seat for this edge, an id the edge made for itself at start. Answers `200` `{until, after, returning}`: `until` is when the hold runs out; `after` is the number of the last saying the edge must not speak; `returning` says whether an edge held this meeting before | `404`; `409` another edge holds it, or the meeting ended: the edge takes another meeting |
| `PUT /venue/meetings/{id}/edge/{edge}` | | renews the hold: `200` `{until}`. Every 2 seconds | `409` the hold is another's or ran out, or the meeting ended: the edge leaves the venue and stops |
| `DELETE /venue/meetings/{id}/edge/{edge}?why=` | | gives the seat up. `why` is `stopping` (the meeting is wanted again at once), `removed` (the venue removed the smith: the meeting ends) or `ended` (the edge left because the meeting ended) | |
| `POST /venue/meetings/{id}/edge/{edge}/refused` | `{why}` | the venue gave the edge no seat. `why` is one line the convener can read: the venue could not be reached, nobody let the smith in, the address names no meeting. The hold is given up and the meeting is wanted again until its limit | |

An edge takes the seat in the service **before** it joins the venue, so two edges never sit in
one venue; it joins the venue, reports the seats of the venue's `hello`, and only then passes
anything on.

## Seats

| Route | Body | Does |
|---|---|---|
| `PUT /venue/meetings/{id}/seats` | `{edge, at, seats: [{seat, name, voucher?}]}` | every seat the venue reports at that moment, the smith's own left out. The service works out who left and who joined (data model, "Seats reported"). Sent once after joining the venue, and whenever the edge cannot tell what changed |
| `PUT /venue/meetings/{id}/seats/{seat}` | `{name, voucher?}` | as in text: a seat joined |
| `DELETE /venue/meetings/{id}/seats/{seat}` | | as in text: the seat left |

`seat` is the venue's id for one joining of one participant, and `voucher` is that id with the
seat's `since`: by rule V-01 of the interface they are the same for as long as that participant
stays and different once they have left and come back. A seat reported without a voucher is never
taken to be one the meeting already had.

## Hearing

`POST /venue/meetings/{id}/utterances` as in text, with these additions to the body:

| Field | Meaning |
|---|---|
| `words` | the words of the venue's `heard`. At most 4,000 characters |
| `unclear` | `true` with empty `words`: speech that could not be made out |
| `seat` | `"unnamed"` when the venue's `heard` names no seat |
| `began` | when the seat began to speak; `at` is when it finished |

One utterance is one `heard`. The `utterance` id is the venue's.

No route takes sound: a body that is not JSON is refused `415`.

## Speaking

The `said` stream as in text, each event with two more fields: `marked`, the words with the
smith's marks, and `speech`, the id the venue is to know it by. An edge sends a `speak` for every
event whose `to` is `"meeting"` and whose `number` is above `after`, in order, and for nothing
else. Kinds added: `reading`,
`heard-nothing`, `claimed`, `rest-alone`. In a speech venue `how-to-claim` is always
`to: "meeting"`.

| Route | Body | Does |
|---|---|---|
| `PUT /venue/meetings/{id}/said/{number}/spoken` | `{edge, state, characters, why?, at}` | the venue's `spoken`, passed on as it came |
| `PUT /venue/meetings/{id}/speaking/{seat}` | `{began?, ended?}` | the venue's `speech.began` and `speech.ended`, kept only as who is speaking now |

The edge sends the `speak` with `wait` set to `SMITH_WAIT_FOR_SEAT`, and a `stop` when a seat
speaks or joins while the venue is speaking it. It sends nothing it was told before it took the
seat. What follows a stop is the service's to decide and arrives as further sayings.

## What an edge is never told

A person, a subject, a claim or its code, a leave, a basis, an answer given to the asker alone or
what it was about, or any utterance once it has been sent. `GET /venue/meetings/{id}` answers an
edge as it answers any venue.
