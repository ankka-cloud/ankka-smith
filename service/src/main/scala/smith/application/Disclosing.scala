package smith.application

import ankka.sdk.ComponentClient
import smith.application.Calls.*
import smith.domain.*

import org.slf4j.LoggerFactory

import scala.concurrent.duration.{Deadline, FiniteDuration}
import scala.util.control.NonFatal

/** Asks, of an answer that is ready, who else in the meeting may make its readings. */
final class Disclosing(client: ComponentClient, reader: Reader, within: FiniteDuration):

  /**
   * Everybody else present, about every reading that was made. They are made in turn and on this
   * thread: a workflow's leaves are good on its step's own thread and refused on any other. One
   * that has not come back in time says nothing, which keeps the answer with its asker.
   */
  def askings(meeting: Meeting, answer: Answer, until: Deadline): Vector[Asking] =
    val readings = answer.basis.readings.distinctBy(r => (r.what, r.path, r.listed))
    def asking(person: String, reading: Reading): Asking =
      def unasked = reader.unasked(reading, person)
      if until.isOverdue() then unasked
      else
        try
          val asked = reader.ask(reading, reading.leave, person, meeting.leaveOf(person))
          if until.isOverdue() then unasked else asked
        catch
          case NonFatal(e) =>
            Disclosing.log.warn("who may make {} could not be asked", reading.what, e)
            unasked
    for
      person  <- meeting.audience(answer.asker).others.toVector.sorted
      reading <- readings
      asked   <- reader.asks(reading).foldLeft(Vector.empty[Asking]) { (sofar, next) =>
        // One that is not a yes settles it for this person: the rest would tell nothing more.
        if sofar.lastOption.exists(_.mayRead != MayRead.Yes) then sofar
        else sofar :+ asking(person, next)
      }
    yield asked

  /**
   * Decides with who is in the meeting now. Where somebody comes or goes before it is given, the
   * askings are made again of who is there then, in the time that is left for all of them.
   */
  def settle(
      meetingId: String,
      question: String
  )(give: (Meeting, Audience, Disclosure) => Act): Unit =
    val until = within.fromNow
    val again = Iterator.continually {
      val meeting  = client.meeting(meetingId)
      val answer   = client.answer(meetingId, question)
      val audience = meeting.audience(answer.asker)
      val asked    = askings(meeting, answer, until)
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

  private val log = LoggerFactory.getLogger(classOf[Disclosing])
