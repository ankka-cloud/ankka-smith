package smith.application

import ankka.sdk.ComponentClient
import smith.application.Calls.*
import smith.domain.*

import java.util.concurrent.{Executors, Semaphore}
import scala.concurrent.duration.{Deadline, DurationInt, FiniteDuration}
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.util.Try

/** Asks, of an answer that is ready, who else in the meeting may make its readings. */
final class Disclosing(client: ComponentClient, reader: Reader, within: FiniteDuration):

  /**
   * Everybody else present, about every reading that was made. They are made side by side, and one
   * that has not come back in time says nothing, which keeps the answer with its asker.
   */
  def askings(meeting: Meeting, answer: Answer, until: Deadline): Vector[Asking] =
    val readings = answer.basis.readings.distinctBy(r => (r.what, r.path))
    val few      = Semaphore(Disclosing.AtOnce)
    val made     =
      for
        person  <- meeting.audience(answer.asker).others.toVector.sorted
        reading <- readings
      yield
        val theirs = meeting.leaveOf(person)
        val asked  = Future {
          few.acquire()
          try reader.ask(reading, reading.leave, person, theirs)
          finally few.release()
        }(using Disclosing.threads)
        (asked, reader.unasked(reading, person))
    made.map { (asked, unasked) =>
      Try(Await.result(asked, until.timeLeft.max(0.seconds))).getOrElse(unasked)
    }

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
  private val Tries  = 10
  private val AtOnce = 16

  private val threads: ExecutionContext =
    ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())
