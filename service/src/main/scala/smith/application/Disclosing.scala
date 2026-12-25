package smith.application

import ankka.sdk.ComponentClient
import smith.application.Calls.*
import smith.domain.*

/** Asks, of an answer that is ready, who else in the meeting may make its readings. */
final class Disclosing(client: ComponentClient, reader: Reader):

  /** Everybody else present, about every reading that was answered. */
  def askings(meeting: Meeting, answer: Answer): Vector[Asking] =
    val readings = answer.basis.answered.distinctBy(r => (r.what, r.path))
    for
      person  <- meeting.audience(answer.asker).others.toVector.sorted
      reading <- readings
    yield reader.ask(reading, reading.leave, person, meeting.leaveOf(person))

  /**
   * Decides with who is in the meeting now. Where somebody comes or goes before it is given, the
   * askings are made again of who is there then.
   */
  def settle(
      meetingId: String,
      question: String
  )(give: (Meeting, Audience, Disclosure) => Act): Unit =
    val again = Iterator.continually {
      val meeting  = client.meeting(meetingId)
      val answer   = client.answer(meetingId, question)
      val audience = meeting.audience(answer.asker)
      val asked    = askings(meeting, answer)
      client
        .forKeyValueEntity(AnswerEntity.id(meetingId, question))
        .call(AnswerEntity.asked)
        .invoke(asked): Unit
      val followed = Record.holdsPrivate(meeting, answer.context, audience)
      val how      = Disclosure.of(audience, answer.basis, asked, followed)
      client.act(meetingId, give(meeting, audience, how)).stale
    }
    if again.take(Disclosing.Tries).forall(identity) then
      throw IllegalStateException("who is present kept changing")

object Disclosing:
  private val Tries = 10
