# Limitations

What the smith does not do, and what it cannot promise.

## Words

- **What was sent to a model cannot be taken back.** When a person takes back their words they are
  removed from the meeting's record. A question that was already asked of the model, and the talk
  shown with it, went to the model's provider and is kept there on the provider's terms.
- **A meeting is held in memory whole.** Every utterance adds an entry to the meeting's state, never
  its words. A meeting of many thousands of utterances becomes slow to answer in.

## What can be read

- **Only a service that serves an OpenAPI document has reading operations**, and only the ones
  that document describes: every `GET` route, and any other marked `x-ankka-reads`. Of any other service the smith can say its status and nothing it holds.
- **The smith reads and changes nothing.** Asked for a change, it says so.
- **The status of a service has a time only where the platform gives one.** A service whose status
  has not changed since the platform began to keep it has none, and the smith says that.

## Who hears an answer

- **An answer given to one person alone keeps their next answers with them.** The model is shown
  what was answered before, so a later answer could repeat it. This lasts until the private answer
  is 20 utterances back or they say yes to the meeting having it.
- **Somebody who arrives late has the same effect** until the convener lets them read what came
  before: an answer that follows one they were not present for goes to its asker alone.
- **A seat nobody has claimed keeps every answer with its asker.** The smith cannot know what a
  person it does not know may read.
- **An administrator who is not a member of an organisation counts as a person who may not read its
  projects**, because the platform's list of readers names members.
- **Whether somebody may read what a service holds is asked with a `HEAD` request under their own
  leave.** The service's route runs, and the request is in that person's traces.

## In a speech venue

- **Nothing here has been tried with sound.** The smith is told words and gives words; turning sound
  into them and back is the venue's. Everything was tried against the stage's stand-in and, on
  2027-01-02, against [ankka-meet](https://github.com/ankka-cloud/ankka-meet) `0.1.0` with its made
  media server. Both keep the [interface](../specs/002-meeting-in-speech/contracts/venue-interface.md)
  and carried no sound. How well a venue hears, how the smith sounds and how a meeting with it feels
  are not known.
- **When ankka-meet cannot speak, the smith loses its seat.** The interface has no word for it, and
  what the smith does next has not been tried.
- **What was misheard is taken as said.** The record holds the words the venue heard, which may not
  be the ones spoken.
- **Whoever speaks from a claimed seat speaks as its person**, with what that person may read, a yes
  included. The smith tells no voices apart, and says so when a seat is claimed.
- **What is for one person alone is not spoken.** They read it signed in: an answer not everyone may
  hear, that they may read nothing, that the smith changes nothing, that a question had no answer.
  Of these the meeting is told only that an answer was given to its asker alone.
- **A person who says the smith's own words back while it speaks is not heard.** Three of its words
  or more in a row, and nothing else, are taken for the smith heard through somebody's loudspeaker.
  Where its name is more than one word, it takes the name and two words more.
- **In speech "Smith, yes please" is not a yes.** Only "Smith, yes" and "Smith, no" answer the smith,
  with no other word. While it waits for an answer more than that is kept and does nothing,
  and the smith does not say so.
- **The smith's words heard back wrong are taken as a person's.** A venue is asked not to report the
  smith's own speech. If one does, and mishears a word of it, or runs a speech that was cut short
  into what the smith said next, the words are kept as said from that seat, and where they name the smith it may answer them as that person's question.
- **Two of the smith's words heard back can be a yes.** A venue is asked not to report the smith's
  own speech. If one does, and reports only "Smith, yes" out of "Say Smith, yes or Smith, no", from
  the seat of anybody the smith has asked something, it counts as their yes to what they were asked:
  it cannot be told from their saying it.
- **A claim code that was misheard still works for whoever says it next.** Everybody in the call has
  heard it, it lasts 5 minutes, and whoever says it whole has the seat and the leave of the person
  it was given to. Say it again at once: said whole, it is spent. Nothing ends a claim, and starting
  another leaves the first open, so where somebody else has said it, end the leave at the
  installation.
- **What is said while no edge has the smith's seat is not heard and not kept.** The smith says from
  when to when it heard nothing. It is away for as long as the hold takes to run out, 6 seconds
  unless set, and a little more.
- **A venue that is restarted makes everybody claim again.** Only the venue can say that a seat never
  left, and one that was restarted cannot.
- **An edge has not been run beside a smith on an installation.** It needs a container of its own and
  something that starts it again: ankka hosts only programs that serve HTTP.

## Seats and leaves

- **A venue that stops without saying that its seats left leaves them in the meeting**, and the
  leaves of their people stand until their own bound.
- **What people said before somebody came can be repeated to them.** The model is shown the last 20
  utterances its asker may read, and an answer to the meeting can hold some of them, whoever has come
  since. An answer that was given earlier is not repeated so.
- **A claim code said in a long sentence is lost.** In an utterance of more than 12 words it claims
  nothing and its claim is refused, so that nobody else can use it. The person starts another claim.
- **A leave given after its meeting ended stands until its bound**, or until the person ends it. The
  smith reads nothing with it.
- **A question that was open when the smith was restarted is not answered.** It is said to be
  unanswered, and can be asked again.

## What the tests show

- **The scenarios run against a stand-in installation.** They show that the smith keeps its rules.
  They do not show that the platform refuses what the stand-in refuses; only a scene played on an
  installation does. The scenes were last played on one on 2026-12-26: ankka `0.23.0`, on one
  machine, with `claude-sonnet-5-6`.
- **The time of an answer was measured there and nowhere else.** 115 of 115 answers about what is
  running came within 10 seconds, half of them within 5.1. No answer from a service's own reading
  operation was timed.
- **What the model reads is its own choice, and changes from one playing to the next.** Asked
  about a project its asker may not read, it may list the asker's projects and say that it does not
  know, in place of saying that nothing could be read. That answer names a refused reading, so it goes
  to the asker alone, and so do those that follow it. `installation.yaml` fails where that happens.
