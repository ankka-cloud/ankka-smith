# Feature Specification: A meeting held in speech

**Feature Branch**: `002-meeting-in-speech`

**Created**: 2026-12-27

**Status**: Draft

**Input**: User description: "A meeting held in speech: the smith joins a real call through a media edge, hears what people say, and answers aloud, under the same rules as the meeting held in text. The edge holds nothing and can be restarted mid-meeting."

## What this is

The meeting held in text settled whose authority the smith answers with. This feature gives it
ears and a voice and changes none of that. A convener invites the smith to a meeting in a speech
venue: a conferencing system that hears what each seat says and speaks what a participant gives
it. That system will be a member of the ankka family and is not built yet, so this feature builds
the smith's side and writes down the interface between them: the venue tells the smith who joined,
who left, who is speaking and the words each seat said; the smith gives the venue the words of its
replies, marked for how they are spoken, and the venue speaks them in the meeting. The stage
supplies a stand-in venue that keeps the same interface.

A person still says who they are by claiming their seat, now by speaking the claim code; an answer
is still spoken to the meeting only when everyone present may read it; a yes is still a yes only
from the person the smith asked.

What it adds is the edge: the part that holds the smith's seat in the venue and passes what is
heard and what is to be spoken between the venue and the smith. It holds nothing. No words, no
claim, no decision and no record lives there, so it can be stopped in the middle of a meeting and
another started, and the meeting goes on.

The people it serves:

- **A person in a meeting** who asks in ordinary speech and hears the answer, without typing.
- **The convener**, who invites the smith to the venue the meeting is in.
- **Whoever is responsible for what the installation holds**, who can tell that nothing was
  spoken to a meeting that someone in it may not read, and that the smith was never given the sound
  of anyone's voice.
- **Whoever runs the smith**, who can stop and start the edge at any moment and lose nothing.
- **The maintainers**, who play a written scene in speech and learn whether it still behaves, with
  no person in the meeting.
- **Whoever builds the speech venue**, who has the interface written down and a way to check a
  venue against it.

## Clarifications

### Session 2026-12-27

- Q: Which venue carries the speech? → A: A conferencing system of the ankka family, which is not
  built yet. This feature builds the smith's side of the interface to it and writes the interface
  down. (First answered "Google Meet"; changed the same day, when the plan's research found that
  Google ends the Meet Media API on 2027-01-15 and that every other way in is a browser that
  imitates a person.)
- Q: Where is sound turned into words, and words into speech? → A: In the speech venue. It tells
  the smith the words each seat said, and speaks the text the smith gives it, which the smith marks
  for how it is spoken. No sound reaches the smith. The hearing and speaking services are the
  venue's to choose; Deepgram and ElevenLabs are noted for that project as the person's first
  choice.
- Q: What is the edge? → A: A thin process that holds the smith's seat in the venue for one
  meeting: a two-way stream to the venue on one side, the smith's service on the other. It holds
  nothing; any number may run; one is stopped and another takes over.
- Q: Several people may speak from one seat and the smith cannot tell their voices apart. How does
  a claimed seat count? → A: As its person's alone. Everything said from a claimed seat is taken as
  said by the person who claimed it, a yes included. The smith says so when the seat is claimed. No
  voice is recognised.
- Q: Where does the stage play its scenes in speech? → A: In a stand-in speech venue of its own,
  as it supplies the text venue. It keeps the interface exactly and carries no sound: a staged
  participant's line is given to it as what the venue heard from that seat, whole, in part or not
  made out, and it tells the stage what the smith gave it to speak.
- Q: Are the words heard from a seat nobody ever claims kept? → A: Yes, as in text. Every utterance
  is kept; the smith says on arriving that it keeps the words it hears. Only the convener removing
  the meeting removes the words of a seat that was never claimed.
- Q: When the edge stops and the meeting has not ended, who starts another? → A: Nobody has to.
  Another takes the seat by itself, and one is asked for until it holds the smith's seat or the
  limit ends the meeting. An operator stopping one on purpose is treated the same.
- Q: Do the proposed glossary terms stand? → A: Yes, all six: speech venue, edge, away, hear, speak
  and sound, with speech venue, hear, speak and sound defined as the venue hearing and speaking.
- Q: Do "marks" and "interface" stand as glossary terms? → A: Yes, both.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ask in speech and hear the answer (Priority: P1)

The convener invites the smith to a meeting in a speech venue. The smith takes a seat, says what it
is, and from then on hears what each seat says and keeps the words as that seat's utterance. A
person present asks a question by speaking it; the smith answers as it does in text, and speaks an
answer given to the meeting. An answer given to the asker alone is not spoken: the meeting hears
only that it went to the asker, who reads it signed in. The smith is given words and never sound,
and it marks a reply for how it is spoken without changing its words.

**Why this priority**: It is the feature. People in a meeting talk; a participant that must be
typed to is not in the meeting.

**Independent Test**: With one person present in a speech venue who may read one project of two
services, that person asks by speaking which services are running; the smith speaks an answer that
matches the systems, the utterance holds the words heard, and the words the venue was given to
speak are the words of the answer kept.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/attending.feature`: the smith takes a seat in a speech venue when it is invited to one
- added `features/meeting/attending.feature`: a speech venue the installation does not list is refused
- added `features/meeting/attending.feature`: the convener is told when the smith cannot take a seat in the venue
- added `features/meeting/attending.feature`: the smith leaves the venue when the meeting ends
- added `features/meeting/attending.feature`: the meeting ends when the venue removes the smith
- added `features/meeting/attending.feature`: the smith tells a meeting in speech that it keeps the words it hears
- added `features/speech/hearing.feature`: what a seat says in a speech venue is kept as an utterance of the words heard
- added `features/speech/hearing.feature`: the smith refuses sound
- added `features/speech/hearing.feature`: what two seats say at once is kept as two utterances
- added `features/speech/hearing.feature`: what the smith says is never heard as a seat's utterance
- added `features/speech/hearing.feature`: what the smith was stopped saying is never heard as a seat's utterance
- added `features/speech/hearing.feature`: the smith's own question heard back says yes to nothing
- added `features/speech/hearing.feature`: words the venue reports from no seat are an unidentified seat's
- added `features/speech/hearing.feature`: speech the smith cannot make out is kept without words and is not replied to
- added `features/speech/speaking.feature`: an answer given to the meeting is spoken
- added `features/speech/speaking.feature`: an answer given to the asker alone is not spoken
- added `features/speech/speaking.feature`: a spoken answer keeps its basis and does not speak it
- added `features/speech/speaking.feature`: the smith says that it is reading when an answer is not ready soon
- added `features/speech/speaking.feature`: marks change how a reply is spoken and never its words
- added `features/speech/speaking.feature`: what a system gives is spoken as words and never as marks

---

### User Story 2 - Claim your seat by speaking the claim code (Priority: P1)

A person signs in, starts a claim and is given a claim code, as in text. They speak it from their
seat. When the smith hears the whole code from a seat nobody has claimed, the seat is theirs, and
the smith says so, and says that whatever is said from that seat is now taken as theirs. A code
heard in part, or among too many other words, claims nothing. A yes works the same way: it counts
when the words the smith's question said to say are heard from the seat of the person it asked.

**Why this priority**: Nothing is read for a seat nobody has claimed, so without this no question
in speech is answered. Hearing is less exact than reading, and a claim is the one place a mishearing
must never give a seat to the wrong person.

**Independent Test**: In a speech venue with three seats, one person speaks their claim code and is
then answered; a second person speaks half of theirs and their seat stays unidentified; the first
person's code spoken again from the third seat claims nothing.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/claiming.feature`: a claim is proved when its claim code is heard from the seat
- added `features/meeting/claiming.feature`: a claim code heard in part claims nothing
- added `features/meeting/claiming.feature`: whatever is said from a claimed seat is said by its person
- added `features/answering/disclosure.feature`: a yes heard in part gives the meeting nothing
- added `features/answering/disclosure.feature`: a yes with other words gives the meeting nothing in a speech venue

---

### User Story 3 - The edge is stopped and started and the meeting goes on (Priority: P1)

The edge holds the smith's seat in the venue and passes words both ways, and nothing more.
Whoever runs the smith stops it in the middle of a meeting, or it fails, and another takes the
seat. The meeting, its seats, claims,
utterances and answers are as they were, because none of them was ever in the edge. While the edge
is away the smith hears nothing and speaks nothing. When it returns the smith takes the seats as
the venue reports them: a seat the venue says never left keeps its claim; one that left has left;
one the venue cannot vouch for is unidentified. It tells the meeting that it heard nothing in
between, and gives what it had not finished giving, deciding again who may hear it. If no edge
returns within a limit, the meeting ends, so that no person's leave stands in a meeting the smith
cannot hear.

**Why this priority**: The part that joins a venue is the part that fails: a network drops, a
venue is restarted. If the meeting lived there, every failure would lose it, and every restart would
be a place where what a person may hear is decided from stale state.

**Independent Test**: In a meeting in speech with two people present, stop the edge while the smith
is speaking an answer and start another; both people are still present without claiming again, the
smith says it heard nothing in between and speaks the answer again, and nothing about the meeting
is found where the stopped edge ran.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/speech/edge.feature`: the meeting goes on when the edge is stopped and another is started
- added `features/speech/edge.feature`: the edge holds nothing of the meeting
- added `features/speech/edge.feature`: a person whose seat never left is present when the edge returns
- added `features/speech/edge.feature`: a seat that left while the edge was away has left
- added `features/speech/edge.feature`: a seat that joined while the edge was away is an unidentified seat
- added `features/speech/edge.feature`: a seat the venue cannot say never left is an unidentified seat
- added `features/speech/edge.feature`: the smith tells the meeting that it heard nothing while the edge was away
- added `features/speech/edge.feature`: an answer that was being spoken when the edge stopped is given again
- added `features/speech/edge.feature`: an answer that became ready while the edge was away is given when it returns
- added `features/speech/edge.feature`: the meeting ends when no edge returns in time
- added `features/speech/edge.feature`: another edge takes the seat when the edge stops
- added `features/speech/edge.feature`: a second edge holds no seat

---

### User Story 4 - The smith speaks as a participant does (Priority: P2)

Speech takes time, and people speak over each other. The smith waits for a seat to finish before
it speaks. When a seat speaks while the smith is speaking, the smith stops; what it had not yet
said stays readable with the reply. And because a spoken answer is given over several seconds, the
rule about who may hear it holds for all of them: when a seat joins while an answer is being
spoken, the smith stops, and the rest stays with the asker alone.

**Why this priority**: A participant that talks over people is removed. And an answer that is still
being spoken when a stranger arrives is an answer given to someone the rule never counted.

**Independent Test**: The smith is speaking a long answer; a person speaks, and the smith stops
within a second and the reply still reads whole, signed in. In another meeting a seat joins in the
middle of an answer; the smith stops and tells the meeting that the rest went to the asker alone.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/speech/speaking.feature`: the smith waits for a seat to finish before it speaks
- added `features/speech/speaking.feature`: the smith stops speaking when a seat speaks
- added `features/speech/speaking.feature`: a reply the smith stopped speaking is kept whole
- added `features/answering/disclosure.feature`: a seat that joins while an answer is being spoken stops it

---

### User Story 5 - A scene played in speech, and a venue checked against the interface (Priority: P2)

A maintainer plays a scene in speech. The stage supplies a stand-in speech venue, as it supplies
the text venue; staged participants take seats in it and their lines are heard there, their claim
codes among them, and the smith reaches it through the same edge and the same interface the
family's venue will keep. An expectation about what the smith spoke is held against what the venue
was given to speak, never against what the smith says it spoke. A scene may stop the edge at a cue.
A scene written for a text venue plays in a speech venue without change. Whoever builds the real
venue runs the stage's checks of the interface against it.

**Why this priority**: Hearing in part, speaking over, a seat joining mid-answer and the edge's
restart cannot be tested by one request. The stage is how stories 1 to 4 are shown to work, and it
is held to the same rules as a person: it claims by speaking the code. And an interface that only
its author has kept is not yet an interface.

**Independent Test**: A scene of two staged participants and six lines that passes in a text venue
is played in a speech venue against a smith whose model is scripted, and passes; the same scene
with the edge stopped after the third line passes; an expectation of words the smith did not speak
fails, naming the line. The stage's checks of the interface pass against its own stand-in venue,
and fail against a venue that breaks one rule.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/stage/scene.feature`: the stage plays a scene in a speech venue
- added `features/stage/scene.feature`: a staged participant claims its seat by speaking its claim code
- added `features/stage/scene.feature`: an expectation of what the smith spoke is held against what the stage heard
- added `features/stage/scene.feature`: a scene stops the edge and starts another at a cue
- added `features/stage/scene.feature`: a scene written for a text venue plays in a speech venue
- added `features/stage/scene.feature`: the stage checks a speech venue against the interface

---

### User Story 6 - Words heard are taken back like words typed (Priority: P3)

A person takes back their words in a meeting in speech. The words the smith heard them say go, as
typed words do. There is no sound to remove, because the smith was never given any. A person can
read, signed in,
the words the smith heard them say, so they know what they would be taking back.

**Why this priority**: The rule exists already; this story only shows that speech adds nothing a
person cannot remove.

**Independent Test**: A person asks a question by speaking, is answered, reads the words the smith
heard, and takes them back; no place the meeting can be read from returns the words.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/words.feature`: a person reads the words the smith heard them say
- added `features/meeting/words.feature`: words heard are taken back as words typed are

---

### Edge Cases

- Two people speak at once from different seats: each seat's speech is its own utterance.
  *(`hearing.feature`: what two seats say at once is kept as two utterances)*
- Several people speak from one seat: everything is taken as its person's once the seat is claimed,
  and as an unidentified seat's before. *(`claiming.feature`: whatever is said from a claimed seat
  is said by its person)*
- The venue hears the smith's own speech from a seat: it is not kept as that seat's
  utterance and is never a yes or a claim code. *(`hearing.feature`: what the smith says is never
  heard as a seat's utterance)*
- A claim code is heard wrongly: it claims nothing, the seat stays unidentified, and the smith tells
  the seat how a person claims a seat. The code is not matched by likeness.
  *(`claiming.feature`: a claim code heard in part claims nothing)*
- Everyone in the meeting hears a claim code as it is spoken: it has been used by then, and works
  once. *(001, `claiming.feature`: a claim code works once)*
- A question is heard wrongly: the answer names the question as the smith heard it, as every answer
  does, so the asker hears what was answered and may ask again.
- A person speaks while the smith is speaking: the smith stops. *(`speaking.feature`: the smith
  stops speaking when a seat speaks)*
- A seat joins while an answer is being spoken: the smith stops, and what was not spoken stays with
  the asker alone. *(`disclosure.feature`: a seat that joins while an answer is being spoken stops
  it)*
- The edge stops while a person is speaking: what was being said then is not heard and not kept;
  the smith says since when it heard nothing. *(`edge.feature`: the smith tells the meeting that it
  heard nothing while the edge was away)*
- The edge stops while a claim code is being spoken: the code claims nothing; the claim stands
  until it runs out and the person speaks it again.
- The asker leaves while the edge is away: when it returns, their seat has left, and their answer
  is kept for them alone. *(`edge.feature`: a seat that left while the edge was away has left)*
- The venue gives the smith no seat, or cannot be reached: the
  convener is told, and the meeting ends if no seat is taken within the limit.
  *(`attending.feature`: the convener is told when the smith cannot take a seat in the venue)*
- The venue removes the smith: the meeting ends; the smith does not come back.
  *(`attending.feature`: the meeting ends when the venue removes the smith)*
- Two edges are started for one meeting: only one holds the smith's seat; the other takes none.
  *(`edge.feature`: a second edge holds no seat)*
- A person the installation does not know speaks and never claims a seat: their words are kept as
  an unidentified seat's, and go only when the convener removes the meeting.
- The venue reports words from no seat it can name: they are kept as an unidentified seat's and
  nothing is read for them. *(`hearing.feature`: words the venue reports from no seat are an
  unidentified seat's)*
- A record's text holds something that looks like a mark: it is spoken as words, or left out, and
  never changes how anything is spoken. *(`speaking.feature`: what a system gives is spoken as
  words and never as marks)*
- The venue itself is restarted and gives every seat a new name of its own: no seat can be said
  never to have left, so every seat is unidentified and each person claims again.
  *(`edge.feature`: a seat the venue cannot say never left is an unidentified seat)*
- The convener names a venue the installation's operator has not listed: the invitation is refused. *(`attending.feature`: a speech venue the installation does not list is
  refused)*

## Requirements *(mandatory)*

Every requirement of the meeting held in text (`specs/001-meeting-in-text`) holds in a speech
venue unless one below says otherwise. "Said from a seat" there means, here, heard from it.

### Functional Requirements

**Attending a speech venue**

- **FR-001**: A person of the installation MUST be able to invite the smith to a meeting in a
  speech venue by naming the meeting there. The venue MUST be one the installation's operator has
  listed; any other is refused. The smith MUST take one seat in the venue, under a name that says
  it is the smith.
- **FR-002**: Where the smith cannot take a seat (the venue cannot be reached, or gives it none),
  the convener MUST be told why, and the meeting MUST end if no seat is taken within a limit
  the installation sets (5 minutes by default).
- **FR-003**: On arriving, the smith MUST say to the meeting, in speech, what the meeting held in
  text has it tell (what it is, that it answers only a person who has claimed a seat, how to claim
  one), and that it keeps the words it hears and how a person takes theirs back.
- **FR-004**: The smith MUST leave the venue when the meeting ends. When the venue removes the
  smith's seat, the meeting MUST end and the smith MUST NOT take a seat again.

**Hearing**

- **FR-005**: What a seat says MUST be kept as an utterance of that seat: the words the venue
  heard, the seat, its person once claimed, and the time. The seat an utterance is kept under MUST
  be the seat the venue reports; where the venue names none, the words are an unidentified seat's.
  The words of an unidentified seat are kept as any are.
- **FR-006**: The smith MUST be given words and never sound. No part of the smith takes, passes on
  or keeps sound; sound sent to it MUST be refused.
- **FR-007**: What seats say at the same time MUST be kept as separate utterances, each under its
  own seat.
- **FR-008**: What the smith itself says MUST NOT be kept as any seat's utterance, and MUST NOT
  count as a claim code or a yes, even when the venue reports it as heard from a seat. Fewer than
  three of its words, or than its name and two more where its name is several words, cannot be told
  from a person's when they are reported by themselves, and are taken as one's. See FR-012
  for what is then a yes.
- **FR-009**: Speech the venue could not make out MUST be kept as an utterance without words, and
  the smith MUST NOT reply to it or read anything for it.
- **FR-010**: No voice is recognised. Everything heard from a claimed seat MUST be taken as said by
  the person who claimed it. When a seat is claimed, the smith MUST tell the meeting so. How a
  person claims a seat is said to the meeting, since a speech venue says nothing to one seat only.

**Claiming and yes, heard**

- **FR-011**: A claim MUST be proved only when its whole claim code is heard from a seat nobody has
  claimed. A code heard in part, or heard differently from how it was given, MUST claim nothing: a
  code is never matched by likeness. The words of a claim code MUST be ones that are told apart
  when heard.
- **FR-012**: A yes MUST count only when the words the smith's question said to say, naming the
  smith, are heard whole from a seat of the person it asked. Anything else is not a yes:
  in a speech venue the name and a yes with any other word is none, whenever it is said.

**Speaking**

- **FR-013**: An answer given to the meeting MUST be spoken to the meeting. An answer given to the
  asker alone MUST NOT be spoken; the smith speaks only what the meeting held in text has it tell
  the meeting (that the answer went to the asker alone, and about an unidentified seat). The asker
  reads it, and the smith's question about giving it to the meeting, signed in.
- **FR-014**: The basis of a spoken answer MUST be kept as any answer's is and MUST NOT be spoken.
  Every reply spoken MUST also be kept in words, readable as a reply in a text venue is.
- **FR-034**: The smith MUST give the venue each reply as its words with marks that say how they
  are spoken: where to pause, what to stress, how a name, a number or a time is read. The marks
  MUST NOT add, remove or change a word: the reply without its marks is the reply kept. Marks are
  the smith's own; nothing a person said, a system returned or the model wrote is ever taken as a
  mark.
- **FR-015**: When an answer is not ready within a few seconds of the question (3 by default), the
  smith MUST say, once, that it is reading.
- **FR-016**: The smith's speech MUST NOT begin while a seat is speaking, up to a limit (5 seconds
  by default), after which it may.
- **FR-017**: When a seat speaks while the smith is speaking, the smith's speech MUST stop within a
  second. The reply MUST be kept whole, with how much of it was spoken.
- **FR-018**: Who may hear an answer MUST hold for as long as it is being spoken. When a seat joins
  the meeting while an answer is being spoken, the smith MUST stop, tell the meeting that the rest
  went to the asker alone, and keep the answer as given to the asker alone from then on.

**The edge**

- **FR-019**: The edge MUST hold nothing of a meeting beyond what is passing through it at that
  moment: no utterance, claim, claim code, answer, basis, decision or setting, and no leave or
  sign-in of any person. Nothing of a meeting MUST remain where an edge ran after it stops.
- **FR-020**: The edge MUST decide nothing. Which seat said what is the venue's report; whether to
  reply, what may be spoken and to whom are decided where the meeting is kept. The one thing an
  edge does unasked is tell the venue to stop the smith's speech when a seat speaks or joins.
- **FR-021**: When the edge stops for any reason other than the meeting ending or the venue
  removing the smith, the meeting MUST NOT end, and another edge MUST take the smith's seat without
  anyone doing anything; one is asked for until it does or FR-025 ends the meeting. Seats, claims, utterances, answers and the way of addressing MUST be as they were.
- **FR-022**: When an edge returns, the smith MUST take the seats as the venue reports them then. A
  claimed seat keeps its claim only where the venue reports it as the same seat and as never having
  left. A seat that left has left, with everything that follows for its person. Any other seat is
  an unidentified seat.
- **FR-023**: When an edge returns, the smith MUST tell the meeting that it heard nothing, and
  since when. Nothing said while the edge was away is kept.
- **FR-024**: An answer that was being spoken when the edge stopped, or that became ready while it
  was away, MUST be given when the edge returns, with who may hear it decided then.
- **FR-025**: When no edge has taken the smith's seat within a limit the installation sets (5
  minutes by default), the meeting MUST end, and every leave given in it MUST end.
- **FR-026**: At most one edge MUST hold the smith's seat in a meeting. A second takes none.

**Words**

- **FR-027**: A person MUST be able to read, signed in, the words the smith heard them say, and to
  take them back as in a text venue. Taking back MUST leave no words; by FR-006 there is no sound.

**The interface**

- **FR-035**: The interface between the smith and a speech venue MUST be written down as a
  contract: what the venue tells the smith (the seats and since when each has been there; a seat
  joining and leaving; a seat beginning and ceasing to speak; the words a seat said, or that they
  could not be made out; how far the smith's speech has got and why it stopped; that the smith was
  removed) and what the smith tells the venue (what to speak, with its marks; to stop; that it
  leaves). It MUST carry no sound, and nothing about a person, a claim, a leave or an answer given
  to the asker alone.
- **FR-036**: The contract MUST say what a venue does by itself: gives each joining of a seat a
  name of its own that is never used again; holds the smith's speech while a seat is speaking and
  stops it when a seat speaks or joins; speaks nothing twice; ends the smith's speech when the
  smith's seat leaves.

**The stage**

- **FR-028**: The stage MUST supply a stand-in speech venue that keeps the interface, and play a
  scene in it against a running smith and its edge: each staged participant takes a seat, its lines
  are heard there, and the stage is told what the smith gave the venue to speak. The edge MUST
  reach the stand-in exactly as it will reach the family's venue.
- **FR-029**: A staged participant that plays a person MUST claim its seat by speaking the claim
  code that person was given, signed in as them. The stage MUST have no way to put words into a
  meeting except as heard from a seat in its venue.
- **FR-030**: An expectation MUST be able to say what the smith spoke, and that it spoke nothing.
  It MUST be held against what the venue was given to speak.
- **FR-031**: A scene MUST be able to say that the edge is stopped at a cue, that a line is heard
  only in part or not made out, and that two lines are said at once. A cue MUST be able to wait for
  the smith to finish speaking.
- **FR-032**: A scene written for a text venue MUST play in a speech venue without change, and
  against a scripted model end the same way.
- **FR-033**: The stage MUST be able to check any speech venue against the contract and report each
  rule as kept or broken. Its own stand-in MUST pass every check.

### Key Entities *(each a term in the project glossary)*

- **Speech venue**: a venue that hears what each seat says and tells the smith the words, and
  speaks what the smith gives it. The family's conferencing system, not built yet; and the stage's
  stand-in.
- **Edge**: the part of the smith that holds its seat in a speech venue and passes words between
  the venue and the smith. It holds nothing. It may be away.
- **Marks**: what the smith adds to a reply's words to say how they are spoken.
- **Utterance**: as before; its words are the words the venue heard. It may be without words when
  the speech could not be made out.
- **Reply**: as before; in a speech venue it is spoken, and keeps how much of it was.
- **Claim code** and **yes**: as before; heard whole from the seat, or they are nothing.
- **Scene**: as before; it may be played in a speech venue and may stop the edge at a cue.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: When a person present asks in speech which services of a project are running, the
  venue is given the answer to speak within 10 seconds of telling the smith the question, in 95 of
  100 questions, and is given something to speak within 4 seconds in every one.
- **SC-002**: Over a scene in speech of at least 40 questions asked by people with different
  permissions, nothing the venue was given to speak rests on a reading that some person present
  may not make without the asker's yes, and nothing it was given names a project, service or record
  from an answer still given to the asker alone.
- **SC-003**: Of 20 claim codes heard whole, every one proves its claim; of 20 heard with one word
  wrong or missing, none claims a seat.
- **SC-004**: The stage's stand-in venue passes every check of the interface, and for each rule of
  the contract a venue that breaks only that rule fails the check of it.
- **SC-005**: With the edge stopped at 10 different moments of a scene and another taking over by
  itself, no seat, claim, answer or utterance already kept is lost; no person present has to claim
  again; the meeting takes its next question within 30 seconds; and nothing of the meeting is found
  where any stopped edge ran.
- **SC-006**: The venue is told to stop the smith's speech within 1 second of telling the smith
  that a seat began to speak, in 19 of 20 times.
- **SC-007**: Over a whole scene, nothing the smith was sent, passed on or keeps holds sound; and
  after a person takes back their words, none of those words can be found in anything the smith
  keeps, checked within 5 seconds.
- **SC-008**: A scene of 6 staged participants and 60 lines plays in a speech venue to its end in
  under 5 minutes against a scripted model, and passes wherever it passes in a text venue.
- **SC-009**: For 50 replies of every kind the smith gives, the words given to the venue with their
  marks taken off equal the words of the reply kept, and no mark was written by anything but the
  smith.

## Assumptions

- **The rules are the meeting held in text's.** Seats, claims, leaves, the way of addressing, who
  may hear an answer, both yeses, the surface and taking back are as `specs/001-meeting-in-text`
  has them. This feature changes how words arrive and how replies leave, and nothing about who may
  read what.
- **The speech venue is a system of the ankka family that does not exist yet.** This feature builds
  the smith's side, the edge, the contract and the stage's stand-in. Nothing here is tried against
  a venue that carries real sound; the limitations say so. No existing meeting product is joined.
- **The venue hears and speaks.** Turning sound into words and words into sound, choosing the
  services that do it, saying to people that it does, and what happens to the sound are the
  venue's. The smith is told words and gives words.
- **The venue reports which seat words came from, and gives each joining of a seat its own name.**
  Claims rest on the first; keeping a claim when the edge is stopped rests on the second.
- **No voice is recognised.** A person answers for their seat. People who share a seat share its
  person's standing; the smith says so when the seat is claimed, and the limitations say it.
- **The smith has a voice and no face.** Its video, and every other render of the surface, is a
  later feature. The surface is steered as in text.
- **A venue is admitted by the installation's operator**, who lists the venues a convener may name
  and supplies what admits the smith to each.
- **One language in a meeting.** The venue says which; the smith's own words are English in this
  feature, whatever the venue says.
- **The answer to the asker alone is read, not heard.** The asker reads it signed in, on their own
  surface, as in text. Speaking it to one seat only is a later feature.
- **The convener ends the meeting, sets the way of addressing and removes the meeting as in
  text**, signed in. Nothing said in speech is an instruction to do any of them.
- **The stage's stand-in venue is the stage's own**, like its text venue, and carries no sound. It
  shows that the smith keeps its rules and the interface in speech. It shows nothing about how well
  a real venue hears.
- **Staged participants are scripted**, as before.
- **Acts on a system, ankka-forge and the renders remain later features.**
