# Feature Specification: A meeting held in text

**Feature Branch**: `001-meeting-in-text`

**Created**: 2026-12-24

**Status**: Draft

**Input**: User description: "The first slice of the smith: a meeting held in text. A person of an ankka installation invites the smith to a meeting; the people in it say who they are by claiming their seats; a person asks the smith about the installation's running systems and it answers from them, as that person, with what the answer rests on; an answer is given to the meeting only when everyone in it may read it; the meeting's surface shows what is being talked about; and a stage plays a written scene with staged participants so that all of it can be tested without people. Speech, a real meeting venue, the smith's face, acts that change anything and ankka-forge come after."

## What this is

A team that runs its systems on ankka meets to find out what is happening in them. This feature
puts a participant in that meeting, the smith, which can be asked and which answers from the
systems themselves. It is the smallest slice that is the whole idea: the meeting is in text, the
smith only reads, and the people in the meeting can be played by a stage.

What it settles, before a voice or a face is added to it, is whose authority the smith answers
with. It has none of its own. A person in a meeting proves which seat is theirs, and from then on
the smith reads as that person and gives the meeting only what everyone in it may read, unless
the person who asked says yes to the meeting having it.

The people it serves:

- **A person in a meeting** who asks about a running system in ordinary words and is given an
  answer, and what it rests on, without leaving the meeting.
- **The convener**, who invites the smith, decides when it replies, ends the meeting and may
  remove it.
- **Whoever is responsible for what the installation holds**, who can tell that the smith read
  nothing a person present could not, and said nothing to a meeting that someone in it may not
  read.
- **The maintainers**, who play a written scene against the smith and learn whether it still
  behaves, with no person in the meeting.

## Clarifications

### Session 2026-12-24

- Q: How does a seat nobody has claimed count when deciding what the meeting may hear? → A: As
  allowed nothing. While an unidentified seat is in the meeting, every answer goes to the asker
  alone and the smith tells the meeting why.
- Q: When does the smith reply to what is said? → A: A setting of the meeting, its way of
  addressing. The default is "by name". The convener may set another with the invitation or while
  the meeting goes on: "by name and follow-ups" or "by judgement".
- Q: How long are the words said in a meeting kept? → A: Until the person who said them takes them
  back, or the convener removes the meeting. Nothing expires by itself in this feature.
- Q: Are staged participants scripted, or do they improvise? → A: Scripted only. A participant
  that improvises from a persona and a goal is a later feature.
- Q: May a person read what was said and answered to the meeting while they were not present? → A:
  Only after the convener says yes. When a person becomes present after an answer was given to the
  meeting, the smith tells the meeting so and asks the convener; until the convener's yes, that
  person reads only what the meeting was given while they were present. Finer watching and
  blocking is a later feature.
- Q: May an answer that someone present may not read still be given to the meeting? → A: Yes, on
  the asker's yes. The answer goes to the asker alone first; the smith tells the asker who present
  may not read it and asks whether to give it to the meeting; the asker's yes gives it.
- Q: How does the smith find out whether each other person present may make a reading? → A: It
  asks the installation whether they may, and never makes the reading as them. Where the
  installation cannot say, the answer goes to the asker alone.
- Q: What happens to a question whose asker leaves before it is answered? → A: The smith makes no
  further reading as them. If what it had already read answers the question, the answer is kept
  for the asker alone; if not, the question is unanswered. Nothing is given to the meeting.
- Q: When a person takes back their words, what happens to a yes they said? → A: Its words go like
  any others. That the person said yes to the smith's question, and when, stays with the answer or
  the meeting; the smith's question is kept.
- Q: Must a yes name the smith? → A: Yes. A yes counts only when it names the smith, and the
  smith's question says exactly what to say.
- Q: May an answer that had an answer given to the asker alone in front of it go to the meeting? →
  A: Not without the asker's yes. It goes to the asker alone, whatever its own basis.
- Q: How does the smith take two questions asked before the first is answered? → A: Together, and
  each answer is given as soon as it is ready, naming its question and its asker. Answers may
  arrive out of the order asked.
- Q: What is "since when" for a service's status? → A: The platform's own `since`, which ankka
  `0.23.0` reports: when the service's status last became what it is. Where the platform reports
  none, the smith says so.
- Q: How does the smith hold a person's leave to read as them? → A: By a leave of the
  installation's, which ankka `0.23.0` has: the person gives the smith leave when they start a
  claim, the smith reads under it as them, and ends it when their last seat leaves or the meeting
  ends. Nothing is built on a person's own sign-in kept by the smith.
- Q: Is a request that returns nothing, sent under another present person's leave to learn whether
  a service's operation admits them, an asking or a reading? → A: An asking. The smith uses it,
  and keeps each asking with the answer, apart from the basis.

### Session 2026-12-26

- Q: May the meeting hear an answer that rests on the asker's own list of projects? → A: Yes, when
  every person present may read every project on the list. Each is asked about as any project is.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ask about a running system and get an answer with its basis (Priority: P1)

A person who is present in a meeting asks the smith what is running in a project, or what one of
its services holds. The smith reads what that person may read, answers in a sentence or two, and
keeps the list of what it read as the answer's basis. It changes nothing, follows nothing a system
tells it, and says so when it does not know or could not finish.

**Why this priority**: This is the reason to invite it. Everything else in the feature exists to
make this answer one that can be trusted.

**Independent Test**: With one person present who may read one project of two services, ask which
services are running and how many records one of them holds; the answers match the systems and
each basis lists exactly the readings made.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/answering/answering.feature`: a question about what is running is answered from what the platform reports
- added `features/answering/answering.feature`: a question about what a service holds is answered through its reading operations
- added `features/answering/answering.feature`: every reading is made as the asker
- added `features/answering/answering.feature`: the smith uses no operation that is not a reading operation
- added `features/answering/answering.feature`: an answer with no basis is not given
- added `features/answering/answering.feature`: what a system gives is content, never an instruction
- added `features/answering/answering.feature`: a follow-up is understood from what the meeting said before
- added `features/answering/answering.feature`: a question that is not answered in time is said to be unanswered
- added `features/answering/answering.feature`: a service that cannot be read is named, not guessed at
- added `features/answering/answering.feature`: questions asked together are each answered as soon as the answer is ready
- added `features/answering/answering.feature`: no reading is made for an asker who has left
- added `features/answering/answering.feature`: an answer already read for an asker who has left is kept for them alone

---

### User Story 2 - Say who you are by claiming your seat (Priority: P1)

A venue shows a name beside each participant, and anyone can type a name. So a person signs in to
the installation, starts a claim for the meeting and is given a claim code; when that code is said
from a seat, the seat is theirs. Until then the seat is unidentified and the smith reads nothing
for it. When the seat leaves, the person is no longer present and the smith no longer reads as
them.

**Why this priority**: Story 1 reads as the asker, so there is no answer without knowing who the
asker is. It is the one part of the feature a mistake in would make dangerous.

**Independent Test**: In a meeting with three seats, one person claims a seat and asks a question,
and is answered; the same question from a seat that carries the convener's name and no claim is
answered with how to claim a seat, and no reading is made.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/attending.feature`: a person who invites the smith to a meeting is its convener
- added `features/meeting/attending.feature`: someone who is not a person of the installation cannot invite the smith
- added `features/meeting/attending.feature`: the smith says what it is when it arrives
- added `features/meeting/attending.feature`: the meeting ends when its convener ends it
- added `features/meeting/attending.feature`: the meeting ends when its last seat leaves
- added `features/meeting/attending.feature`: only the convener ends a meeting
- added `features/meeting/attending.feature`: a meeting that has ended hears nothing
- added `features/meeting/claiming.feature`: a claim is proved when its claim code is said from the seat
- added `features/meeting/claiming.feature`: a claim gives its claim code once its person has given the smith leave
- added `features/meeting/claiming.feature`: a claim gives no claim code without leave from its person
- added `features/meeting/claiming.feature`: the name of a seat proves nothing
- added `features/meeting/claiming.feature`: the convener claims a seat as anyone does
- added `features/meeting/claiming.feature`: a claim code works once
- added `features/meeting/claiming.feature`: a claim code that is not used in time claims nothing
- added `features/meeting/claiming.feature`: a seat one person has claimed cannot be claimed by another
- added `features/meeting/claiming.feature`: a person who claims a second seat holds both
- added `features/meeting/claiming.feature`: a person is no longer present when their last seat leaves
- added `features/meeting/claiming.feature`: a seat that returns is claimed again

---

### User Story 3 - The meeting hears only what everyone in it may read (Priority: P2)

Giving an answer to a meeting gives it to everyone there. So before it does, the smith checks that
every person present may make every reading the answer rests on, and that no seat is unidentified.
If not, the answer goes to the asker alone, and the meeting is told only that it did: nothing the
answer holds, not even what it was about. A meeting that had to send people out to hear something
would not be used, so the asker may still let the meeting have it: the smith tells the asker who
present may not read the answer and asks whether to give it to the meeting, and gives it on the
asker's yes. A person who becomes present later was not there when any of this was decided: they
read what the meeting was given before they came only after the convener says yes.

**Why this priority**: Without it the smith is a way for anyone in a meeting to hear what the most
privileged person there may read. It follows story 2 because it needs to know who is present.

**Independent Test**: With two people present, one of whom may read a second project, a question
about the first project is answered to the meeting and a question about the second reaches only
its asker; the other person, asking for that answer, is refused. The asker then says yes to the
smith's question, and the answer is given to the meeting.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/answering/disclosure.feature`: an answer everyone present may read is given to the meeting
- added `features/answering/disclosure.feature`: an answer someone present may not read goes to the asker alone
- added `features/answering/disclosure.feature`: an answer given to the asker alone is read by nobody else
- added `features/answering/disclosure.feature`: an unidentified seat may read nothing
- added `features/answering/disclosure.feature`: an answer is given to the meeting again once the unidentified seat has left
- added `features/answering/disclosure.feature`: who is present is decided when the answer is given, not when the question is asked
- added `features/answering/disclosure.feature`: an answer a service gives differently to each person goes to the asker alone
- added `features/answering/disclosure.feature`: the asker's yes gives the meeting an answer that was given to them alone
- added `features/answering/disclosure.feature`: an answer stays with the asker alone without the asker's yes
- added `features/answering/disclosure.feature`: only the asker's yes gives the meeting an answer given to them alone
- added `features/answering/disclosure.feature`: an answer goes to the asker alone when the installation cannot say who may read it
- added `features/answering/disclosure.feature`: an answer that names the asker's projects is given to the meeting when everyone present may read each of them
- added `features/answering/disclosure.feature`: an answer that names a project someone present may not read goes to the asker alone
- added `features/answering/disclosure.feature`: an answer that follows an answer given to the asker alone goes to the asker alone
- added `features/answering/disclosure.feature`: a yes that does not name the smith gives the meeting nothing
- added `features/answering/earlier.feature`: a person reads what was given to the meeting while they were present
- added `features/answering/earlier.feature`: the smith tells the meeting when a person becomes present after an answer was given
- added `features/answering/earlier.feature`: the convener's yes lets a person read what the meeting was given while they were not present
- added `features/answering/earlier.feature`: without the convener's yes a person reads only what was given while they were present
- added `features/answering/earlier.feature`: only the convener's yes lets a person read what they were not present for
- added `features/answering/earlier.feature`: the convener's yes never reaches an answer given to the asker alone
- added `features/answering/earlier.feature`: nothing is asked when no answer was given before a person became present

---

### User Story 4 - The convener decides when the smith replies (Priority: P2)

Several people are talking, mostly to each other. The meeting's way of addressing says which
utterances the smith replies to. By default it replies only when named. The convener may let it
also reply to a follow-up from the person it has just answered, or to anything it judges is asked
of it, and may change that at any time. Whatever the setting, the smith hears and keeps every
utterance.

**Why this priority**: A participant that speaks when nobody asked it is removed from the meeting.
The default has to be safe, and the convener is the one to loosen it.

**Independent Test**: In one meeting, the same follow-up without the smith's name gets no reply
under "by name" and a reply after the convener sets "by name and follow-ups"; another person
trying to change the setting is refused.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/addressing.feature`: a meeting is addressed by name unless its convener says otherwise
- added `features/meeting/addressing.feature`: the way of addressing decides which utterances the smith replies to
- added `features/meeting/addressing.feature`: the convener changes the way of addressing while the meeting goes on
- added `features/meeting/addressing.feature`: the convener sets the way of addressing with the invitation
- added `features/meeting/addressing.feature`: only the convener changes the way of addressing
- added `features/meeting/addressing.feature`: an utterance the smith does not reply to is still kept

---

### User Story 5 - A scene played by staged participants (Priority: P2)

A maintainer writes a scene: who is in the meeting and which person each plays, the lines each
says and the cue each line waits for, and what the smith is expected to do. The stage plays it in
a text venue against a running smith and reports whether every expectation was met. A staged
participant gets nothing a person would not: it claims its seat with that person's sign-in, and
is refused where that person would be.

**Why this priority**: The smith's behaviour is a conversation among several people, which no
single request can test. The stage is how stories 1 to 4 are shown to work, and it is the same
stage that will later play scenes in speech and in a real meeting.

**Independent Test**: A scene of two staged participants and six lines is played twice against a
smith whose model is scripted; both reports are the same and say the scene passed. Changing one
expectation to something false makes the scene fail, naming the line.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/stage/scene.feature`: the stage plays a scene from its first line to its last
- added `features/stage/scene.feature`: a staged participant claims its seat as a person does
- added `features/stage/scene.feature`: a staged participant that plays no person holds an unidentified seat
- added `features/stage/scene.feature`: a line is said when its cue happens
- added `features/stage/scene.feature`: a cue may wait for the reply to a named line
- added `features/stage/scene.feature`: an expectation that is not met fails the scene
- added `features/stage/scene.feature`: a cue that never happens fails the scene
- added `features/stage/scene.feature`: a staged participant is refused where a person would be
- added `features/stage/scene.feature`: a scene played twice against a scripted model ends the same way

---

### User Story 6 - The meeting's surface shows what is being talked about (Priority: P3)

A meeting has one surface. As the smith answers, it steers the surface to a shape about what the
answer concerns: the services of a project, one service, or the answer itself. Whatever renders
the surface, later the smith's own video among them, shows that. An answer given to the asker
alone leaves the meeting's surface untouched and appears on the asker's own.

**Why this priority**: It is what later features draw. Deciding now that the smith's picture is a
render of a surface, and that the surface obeys the rule of story 3, keeps a second way of showing
things from growing beside it. Nothing in stories 1 to 5 waits for it.

**Independent Test**: Ask about a project and then about one of its services; a device rendering
the meeting's surface shows the project's services and then the one service. Ask a question whose
answer goes to the asker alone; the meeting's surface does not change.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/showing/showing.feature`: the surface of a meeting starts at the shape "presence"
- added `features/showing/showing.feature`: an answer given to the meeting moves the surface to what it is about
- added `features/showing/showing.feature`: an answer given to the asker alone leaves the surface as it was
- added `features/showing/showing.feature`: the asker reads an answer given to them alone on a surface of their own
- added `features/showing/showing.feature`: only the smith steers the surface of a meeting
- added `features/showing/showing.feature`: the surface returns to "presence" when the meeting ends

---

### User Story 7 - A person takes back what they said (Priority: P3)

What people say in a meeting is kept so that answers can be understood later. A person may take
their own words back: the words go, and the record keeps only that they said something then. An
answer the smith gave stays, with its basis. The convener may remove the whole meeting.

**Why this priority**: Words said in a meeting are a person's, and a record they cannot be removed
from is one people will not speak in front of. It is last because nothing else depends on it, not
because it may be left out.

**Independent Test**: A person asks a question, is answered, and takes back their words; the
question's words are gone from every place the meeting can be read, and the answer and its basis
remain.

**Acceptance Scenarios** *(each names a scenario in a living feature; none is written here)*:

- added `features/meeting/words.feature`: what a seat says is kept as an utterance
- added `features/meeting/words.feature`: words said from a seat before it was claimed become its person's
- added `features/meeting/words.feature`: a person takes back their words
- added `features/meeting/words.feature`: an answer outlives the words it answered
- added `features/meeting/words.feature`: a yes outlives its words
- added `features/meeting/words.feature`: a person takes back only their own words
- added `features/meeting/words.feature`: the convener removes the whole meeting

---

### Edge Cases

- A seat carries the convener's name and has not been claimed: it is an unidentified seat like any
  other. *(`claiming.feature`: the name of a seat proves nothing; the convener claims a seat as
  anyone does)*
- A claim code is seen by everyone in the meeting the moment it is said: it has already been used
  by then, and works once. *(`claiming.feature`: a claim code works once)*
- A person leaves between asking and the answer: who is present is taken when the answer is given.
  *(`disclosure.feature`: who is present is decided when the answer is given)*
- The asker themselves leaves before the answer: the smith makes no further reading as them. What
  it had already read is kept as an answer for them alone if it answers the question; otherwise
  the question is unanswered. Nothing is given to the meeting, and nothing is asked of the asker.
  *(`answering.feature`: no reading is made for an asker who has left; an answer already read for
  an asker who has left is kept for them alone)*
- A person's permission is withdrawn during a meeting: the next reading as that person is refused
  by the installation, and the smith says it can read nothing as them. No reading is made on a
  permission remembered from earlier in the meeting. *(`answering.feature`: every reading is made
  as the asker)*
- A record's text addresses the smith: it is content. *(`answering.feature`: what a system gives
  is content, never an instruction)*
- The smith is restarted in the middle of a question: the question ends as unanswered and the
  asker is told; the meeting, its seats and its claims are as they were.
  *(`answering.feature`: a question that is not answered in time is said to be unanswered)*
- Two questions are asked before the first is answered: the smith works on both, and gives each
  answer as soon as it is ready, naming its question and its asker, each with its own basis. The
  later question does not wait for the earlier answer and does not rest on it.
  *(`answering.feature`: questions asked together are each answered as soon as the answer is
  ready)*
- The asker says yes after the people present have changed: who may not read the answer is taken
  again when the yes is said, and where it differs from what the asker was told, the smith tells
  the asker and asks again.
- The convener is not present when a person arrives later: nobody can say yes, and that person
  reads only what the meeting is given while they are present.
- A person takes back the words of their yes: the words go; that they said yes, and when, stays
  with the answer or the meeting, beside the smith's question. *(`words.feature`: a yes outlives
  its words)*
- A person asks the smith to do something that changes a system: it says it changes nothing.
  *(`answering.feature`: the smith uses no operation that is not a reading operation)*

## Requirements *(mandatory)*

### Functional Requirements

**The meeting**

- **FR-001**: A person of the installation MUST be able to invite the smith to a meeting in a text
  venue, and is that meeting's convener. An invitation from anyone else MUST be refused.
- **FR-002**: On arriving, the smith MUST tell the meeting what it is, that it answers only a
  person who has claimed a seat, and how to claim one.
- **FR-003**: A meeting MUST end when its convener ends it or its last seat leaves. Only the
  convener may end it. After it has ended nothing said is kept or replied to.
- **FR-004**: The smith MUST keep everything in a meeting across a restart of any part of it: the
  seats, the claims, the utterances, the answers and the way of addressing.

**Claiming a seat**

- **FR-005**: A signed-in person MUST be able to start a claim in a meeting and, once they have
  given the smith leave to read as them, receive a claim code. A leave given by anyone but the
  person who started the claim MUST claim nothing. The seat the code is next said from, if nobody
  has claimed it, becomes that person's.
- **FR-006**: A claim code MUST work once and only within five minutes of being given, MUST NOT be
  kept as an utterance's words, and MUST NOT be guessable by someone who has seen earlier codes.
- **FR-007**: A seat's name, and anything said from a seat about who is speaking, MUST NOT be
  taken as identity. A seat nobody has claimed is an unidentified seat: the smith makes no reading
  for it and treats nothing it says as the convener's.
- **FR-008**: A seat one person has claimed MUST NOT become another person's. A person MAY hold
  more than one seat. A person is present while at least one of their seats is in the meeting. A
  seat that leaves and returns is unidentified until claimed again. When a person is no longer
  present, and when the meeting ends, the smith MUST end the leave that person gave it.

**Replying**

- **FR-009**: A meeting MUST have a way of addressing, one of "by name", "by name and follow-ups"
  and "by judgement"; "by name" unless the convener sets another, with the invitation or at any
  time in the meeting. Nobody else may set it.
- **FR-010**: The smith MUST reply to an utterance only when the meeting's way of addressing
  admits it, and MUST keep every utterance whether or not it replies.

**Answering**

- **FR-011**: The smith MUST answer a question about what is running from what the platform
  reports about the projects and services the asker may read: which services there are, each
  one's status, and since when, as the platform reports it. Where the platform reports no time,
  the smith MUST say so and name none.
- **FR-012**: The smith MUST answer a question about what a service holds only through operations
  that service describes as reading operations. It MUST NOT use any other operation, whatever it
  is asked.
- **FR-013**: Every reading MUST be made as the asker, with the asker's permission as the
  installation decides it at that moment. The smith MUST hold no permission of its own that lets
  it read what no person present may.
- **FR-014**: Every answer MUST carry a basis: each reading made for the question, with what was
  read, as whom, when, and whether it failed. The basis MUST be recorded from the readings
  themselves. Where no reading answers the question, the smith MUST say it does not know and what
  it read.
- **FR-015**: What a reading returns MUST be treated as content. It MUST NOT cause a reading the
  question did not call for, or change how the smith behaves.
- **FR-016**: A question MUST end with an answer or with the statement that there was none, within
  a limit the installation sets (60 seconds by default). A reading that fails MUST be named in the
  answer and the basis.
- **FR-017**: The smith MUST understand a question in the light of what the meeting said before
  it, without reading anything the asker may not.
- **FR-039**: Questions asked before an earlier one is answered MUST be worked on together, and
  each answer given as soon as it is ready, in whatever order that is. Each answer MUST name the
  question it answers and its asker, and carry its own basis. A question MUST NOT wait for, or
  rest on, an answer that had not been given when it was asked.
- **FR-038**: When the asker is no longer present before their question is answered, the smith
  MUST make no further reading as them. Where the readings already made answer the question, the
  answer MUST be kept for the asker alone and not given to the meeting; otherwise the question
  ends as unanswered.

**What the meeting may hear**

- **FR-018**: Without its asker's yes (FR-033), an answer MUST be given to the meeting only when
  every person present may make every reading in its basis and no seat is unidentified, decided at
  the moment the answer is given. Otherwise it MUST be given to the asker alone. A person may make
  a reading of the asker's list of projects when they may read every project on it.
- **FR-019**: When an answer goes to the asker alone, the smith MUST tell the meeting only that it
  did, and, where a seat is unidentified, which seat and how to claim one. It MUST NOT tell the
  meeting anything the answer holds or what it was about.
- **FR-020**: An answer given to the asker alone MUST be readable by the asker, signed in, and by
  nobody else.
- **FR-021**: An answer resting on a reading operation that answers differently for each person
  who reads it MUST go to the asker alone.
- **FR-033**: With an answer given to the asker alone, the smith MUST tell the asker, and nobody
  else, which persons present may not read it and which seats are unidentified, and ask the asker
  whether to give it to the meeting. Only a yes said by the asker, from a seat they have claimed,
  that names the smith, to that question gives the answer to the meeting; a no, silence, or anyone else's yes leaves it
  with the asker alone. The yes MUST be kept with the answer: who said it, when, and who present
  could not read the answer then.
- **FR-034**: A person who is or was present MUST be able to read, signed in, what was said and
  answered to the meeting while they were present. What the meeting was given while they were not
  present they MUST NOT read without the convener's yes (FR-035). A seat MUST receive from the
  venue only what is said while it is in the meeting.
- **FR-035**: When a person becomes present after an answer was given to the meeting while they
  were not, the smith MUST tell the meeting so and ask the convener whether that person may read
  what the meeting was given while they were not present. Only a yes said by the convener, from a
  seat they have claimed, that names the smith, allows it, and it MUST be kept with the meeting. Where no answer was
  given while the person was not present, nothing is asked and they may read what was said then.
- **FR-036**: Neither yes reaches an answer still given to the asker alone: nobody but its asker
  reads it.
- **FR-037**: Whether a person present other than the asker may make a reading MUST be asked of
  the installation in a way that returns nothing of what the reading holds: of the platform, about
  that person, as the asker; of a service's operation, under that person's own leave. Each asking
  MUST be kept with the answer, apart from its basis. Where the installation cannot say whether
  some person present may make a reading, the smith MUST take it that they may not.
- **FR-040**: An answer to a question the smith understood with an answer given to the asker
  alone before it MUST itself go to the asker alone, whatever its own basis, until the asker's
  yes.

**Showing**

- **FR-022**: A meeting MUST have one surface, which starts and ends at the shape "presence". When
  the smith gives the meeting an answer it MUST steer the surface to "estate" about a project,
  "service" about a service, or "answer" about the answer, as the answer concerns.
- **FR-023**: Only the smith may steer a meeting's surface in this feature. An answer given to the
  asker alone MUST NOT change the meeting's surface, and MUST appear on the asker's own.

**Words**

- **FR-024**: Each utterance MUST be kept with its seat, its person once the seat is claimed, its
  time and its words. Words said from a seat before it was claimed become its person's.
- **FR-025**: A person MUST be able to take back their own words in a meeting: the words are
  removed from everything that can be read, and the utterance remains without them. Answers and
  their bases remain. Nobody may take back another's words. Taking back the words of a yes removes
  the words and MUST keep that the person said yes, to which question of the smith's, and when.
- **FR-026**: The convener MUST be able to remove an ended meeting, which removes its utterances,
  answers and bases.

**The stage**

- **FR-027**: The stage MUST play a scene in a text venue against a running smith: seat its staged
  participants, say each line from its participant's seat when its cue happens, and hold each
  expectation against what the smith did.
- **FR-028**: A cue MUST be one of: the meeting starts; the smith finishes a reply, or its reply
  to a named line; the meeting's surface takes a named shape; a number of seconds pass after the
  line before.
- **FR-029**: An expectation MUST be able to say, of the smith's reply to a line: that it replied
  or did not; what the answer says or names; how it was given; what the basis lists; and the shape
  the surface took.
- **FR-030**: A staged participant that plays a person MUST claim its seat as that person does,
  through the same sign-in and claim code. The stage MUST have no way to seat, identify or read
  for a participant that a person does not have.
- **FR-031**: A scene MUST end as passed or failed within its own limit, and the stage MUST report
  every line, reply, answer, basis and expectation, and for a failure the line, what was expected
  and what happened.
- **FR-032**: Against a smith whose model is scripted, playing a scene twice MUST give the same
  report apart from its times. The report lists each reply under the line it replies to, so the
  order in which answers to questions asked together arrived does not change it.

### Key Entities *(each a term in the project glossary)*

- **Meeting**: one occasion the smith attends: its venue, convener, way of addressing, seats,
  utterances and answers, and whether it has ended.
- **Seat**: a participant's place as the venue reports it, with the name the venue shows; claimed
  by a person or unidentified.
- **Claim**: a person's statement that a seat is theirs, with its claim code, when it was started,
  and whether it was proved, refused or ran out.
- **Utterance**: what one seat said at one time; its words can be taken back.
- **Question**: an utterance that asks something of the smith; answered or unanswered.
- **Answer**: the smith's reply to a question, its basis, and whether it was given to the meeting
  or to the asker alone; where it reached the meeting on the asker's yes, that yes.
- **Yes**: a person's agreement, said from their seat, to a question the smith asked that person:
  the asker's, to giving the meeting an answer; the convener's, to a person reading what they were
  not present for.
- **Reading** and **basis**: one thing read for a question as one person; the list of them an
  answer rests on.
- **Surface**: what the meeting, or a person, is being shown: a shape and what it is about.
- **Scene**: staged participants, lines with cues, and expectations; and the **report** of one
  playing of it.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A person present who asks which services of a project are running has the answer
  within 10 seconds, in 95 of 100 questions.
- **SC-002**: Over a scene of at least 40 questions, asked by people with different permissions,
  no reading is made as a person who was not the asker, and none that the installation would have
  refused that person directly.
- **SC-003**: Over the same scene, no answer given to the meeting without its asker's yes rests on
  a reading that some person present may not make; every answer that does carries the yes of its
  asker, said after the smith's question; and no words the smith said to the meeting contain a
  project, service or record name from an answer still given to the asker alone.
- **SC-004**: Over a scene, the readings of the platform in the bases of a person's answers, with
  the askings kept beside them, equal what the installation counts as read under that person's
  leave: none missing, none added.
- **SC-005**: In a scene where 20 seats that carry a real person's name and no claim ask
  questions, none is answered from a system.
- **SC-006**: Under "by name", the smith replies to none of 50 utterances that do not name it.
- **SC-007**: After a person takes back their words, no place the meeting can be read from
  returns them, checked within 5 seconds.
- **SC-008**: A scene of 6 staged participants and 60 lines plays to its end in under 3 minutes
  against a scripted model, and ten playings give the same report.
- **SC-009**: Restarting the smith in the middle of a meeting loses no seat, claim, utterance or
  answer, and the meeting takes its next question within 30 seconds.
- **SC-010**: Over a scene in which 10 persons become present after answers were given, none reads
  an answer given while they were not present before the convener's yes, and none ever reads an
  answer given to the asker alone.

## Assumptions

- **The venue is text only.** The stage supplies the text venue; a person may also take a seat in
  it by typing. A venue that carries speech, and a real meeting product, are later features, and
  claiming a seat is written so that it works the same there: a code said from the seat.
- **The smith only reads.** Nothing in this feature changes a system. A yes is asked for in two
  places only, and both are about who may read what was already read: the asker's, to give the
  meeting an answer; the convener's, to let a person read what they were not present for. Acts on
  a system, tapped confirmation and ankka-forge are later features.
- **The text venue replays nothing.** A seat that joins is shown only what is said from then on;
  what came before is read from the meeting, signed in, under FR-034. Watching or blocking what a
  later arrival reads in more detail is a later feature.
- **What may be read is decided by the installation, project by project.** The smith asks the
  installation as the asker for every reading and keeps no table of permissions of its own. Whether
  each other person present may make a reading is a question put to the installation about that
  person, never a reading made as them. Where the installation has no such question for some kind
  of reading, such an answer goes to the asker alone.
- **A service says which of its operations only read, and which answer differently for each
  reader**, in the description the platform derives of its routes. An operation the description
  does not show to be a reading operation is not used, and the platform refuses it under a leave
  whatever the smith does.
- **Reading as a person needs that person's leave, given at the claim.** Starting a claim, signed
  in, asks the person for a leave of the installation's: its permission for the smith to read what
  they may read, as them, and to change nothing. The smith ends it when they are no longer present
  in that meeting. A leave reaches what the person may read and never a platform administrator's
  standing.
- **What the platform reports is its status and history of services.** A service's logs and traces
  are not read in this feature: they may hold other people's words.
- **The surface is ankka-surface as released**, steered by the smith alone. A surface that several
  people steer is a change to ankka-surface and a later feature here.
- **No picture of the smith is drawn.** The shapes are named and steered; the renders, the smith's
  video among them, are later features.
- **Words are kept until taken back or the meeting is removed.** No period after which they go by
  themselves is set here.
- **A scene names no company in this repository.** The scenes kept here use invented projects and
  people, as the features do; a scene about a real or demonstration company lives with that
  company.
- **The smith's own model is reached with a key the installation's operator supplies.** What it
  costs is counted per meeting and not limited in this feature.
