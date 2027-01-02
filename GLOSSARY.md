# Glossary

The words this repository's features and specs use, one meaning each. A word of ankka's own keeps
ankka's meaning; this page defines it only as far as a scenario here needs.

## The platform's words

### installation
One ankka platform: its control plane, its cluster, and every project and service deployed there.
It knows its people and what each may do.

### platform
ankka, as an installation runs it, and what it reports about the projects and services it runs.

### project
A set of services of one installation. What a person may read is decided project by project.

### service
A program deployed to a project, which the platform runs.

### status
What the platform reports about a service: whether it is running, and since when.

### leave
A person's permission, given to one service for a while, to read what that person may read, as
them, and to change nothing: ankka's word. The person gives it and may end it.

Avoid: consent, delegation, grant

### running
A service's status when the platform reports it as serving.

### person
Someone the installation knows, who can sign in to it and whom it allows some things
and not others. Never a seat, and never a staged participant, which plays one.

Avoid: user, member, account

### operation
One thing a service offers to be asked, by a name.

### reading operation
An operation its service describes as only reading: asking it changes nothing the
service holds.

Avoid: query, read endpoint

### model
The language model the smith puts its questions to. A scripted model gives the replies a test
wrote for it, in order.

## The meeting

### smith
The participant this repository builds: it attends a meeting, hears what is said,
replies when it is addressed, and answers from the installation's running systems. It may do only
what a person who is present may do.

Avoid: agent, assistant, bot, avatar

### meeting
One occasion the smith attends, from a person's invitation until it has ended.

Avoid: call, session

### invitation
A person's request that the smith attend a meeting in a venue.

### convener
The person whose invitation brought the smith to a meeting. Only the convener ends the
meeting, changes its way of addressing or removes it. A venue's own word for who controls it,
host, may be someone else.

Avoid: host, owner, organiser

### venue
Where a meeting takes place: it gives each participant a seat and carries what each
seat says. A text venue carries typed words.

### speech venue
A venue that hears what each seat says and tells the smith the words, and speaks what the smith
gives it. The conferencing system of the ankka family is one; the stage supplies a stand-in.

### edge
The part of the smith that holds its seat in a speech venue and passes words between the venue
and the smith. It holds nothing of the meeting, and may be stopped and another started.

Avoid: connector, gateway, client, bridge

### away
The edge is away from when it stops until an edge returns: the smith hears and speaks
nothing in the meeting.

Avoid: offline, disconnected, down

### hear
To be told by a speech venue the words a seat said. What is heard is kept as an utterance.

Avoid: transcribe, listen, recognise

### speak
To give a speech venue the words of a reply, which the venue says so that every seat hears
them. What the smith speaks is also kept in words.

Avoid: voice, announce, read out

### sound
What a seat's speech is before a speech venue has heard it as words, and what the venue makes
of the smith's words. It is the venue's alone: the smith is never given it.

Avoid: audio, recording

### marks
What the smith adds to the words of a reply to say how a speech venue speaks them: a
pause, a stress, how a name, a number or a time is read. Marks change no word, and only the smith
makes them.

Avoid: markup, tags, SSML

### interface
What a speech venue and the smith tell each other, written down as rules a venue keeps
or breaks.

Avoid: protocol, API

### seat
One participant's place in a meeting as the venue reports it: a name the venue shows,
and what is said from it. The name proves nothing.

Avoid: attendee

### claim
A signed-in person's statement that a seat in a meeting is theirs. It is proved when
its claim code is said from that seat.

Avoid: binding, link

### claim code
The short words a claim gives its person to say from their seat. It works once, and
only for a few minutes.

### unidentified seat
A seat nobody has claimed. It may read nothing.

Avoid: guest, anonymous

### present
A person is present in a meeting while a seat they have claimed is in it.

### utterance
What one seat said at one time: the seat, its person once claimed, the time and the
words.

Avoid: message, turn

### words
The text of an utterance. Taking back removes the words and keeps the utterance.

### take back
A person's removal of the words of their own utterances in a meeting.

Avoid: delete, withdraw, redact

### way of addressing
The rule of a meeting that decides which utterances the smith replies to: "by name",
"by name and follow-ups" or "by judgement". "By name" unless the convener says otherwise.

### follow-up
An utterance from the person the smith last replied to, said next by that person, that
goes on from that reply.

### reply
Anything the smith says to a meeting or to a person. An answer is one kind of reply.

### yes
A person's agreement, said from a seat they have claimed and naming the smith, to a question the
smith asked that person. Nothing the smith asks about happens on anyone else's yes, or without one.

Avoid: confirm, approve, consent

## Answering

### question
An utterance, addressed to the smith, that asks something of it.

### asker
The person whose question an answer answers.

### reading
One thing the smith read from the installation for a question, as one person: what the
platform reports, or what a reading operation gave.

### basis
The list of the readings an answer rests on, each with what was read, as whom, when,
and whether it failed. It is what was read, never what the model says was read.

Avoid: sources, citations, evidence

### answer
The smith's reply to a question, resting on a basis. It is given to the meeting or to
the asker alone.

### to the meeting
How an answer is given when everyone in the meeting receives it: because everyone present may
read it, or on the asker's yes.

Avoid: aloud, publicly

### to the asker alone
How an answer is given when only the asker receives it, because someone in the meeting
may not make a reading in its basis.

Avoid: privately

### unanswered
A question for which the smith said there was no answer in time.

## Showing

### surface
What a person or a meeting is being shown, held once and rendered by any device: ankka-surface's
word. A meeting has one; a person has one of their own.

### shape
The form a surface takes: ankka-surface's word. Here "presence", "estate", "service" and
"answer".

### steer
To move a surface to a shape about something: ankka-surface's word.

## The stage

### stage
What plays a scene in a meeting and reports how it went.

### scene
A written meeting: its staged participants, their lines and cues, and its
expectations.

Avoid: script, screenplay, scenario

### staged participant
A participant the stage plays. It holds a seat and may play a person, whose claim it
makes as that person would.

Avoid: puppet, persona, actor

### line
One utterance a scene gives a staged participant to say.

### cue
What must happen before a line is said.

### expectation
What a scene says the smith must do after a line. It is met or not met.

### report
What the stage gives when a scene ends: whether it passed or failed, and every line,
reply, answer, basis and expectation.

## Everyday words
anyone, asked, asks, attends, cancel, changes, convened, customer, empty, ended, ends, everyone, expected, expects, failed, finish, finishes, gave, given, gives, happen, hold, holds, how, invites, joins, judges, kept, know, late, leaves, left, limit, list, lists, longer, made, make, makes, many, minutes, moves, name, named, names, never, nobody, note, nothing, order, orders, pass, passed, play, plays, reader, refused, removes, result, results, said, says, sets, shows, someone, something, started, starts, tells, text, time, twice, what, which, who, whose, why, within, without, arrives, invited, heard, spoken, part, whole, stops, stopped, rest, went, keeps, everything, whatever, returns, ready, once, much, latest, rule, against, checks, broken
