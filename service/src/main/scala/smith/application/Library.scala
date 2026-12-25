package smith.application

import ankka.runtime.SqlSyntax.sql
import ankka.runtime.ViewClient
import ankka.sdk.{ComponentClient, Leaves}
import ankka.surface.{Close, Move}
import ankka.core.EntityId
import org.apache.pekko.NotUsed
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.pattern.after
import org.apache.pekko.stream.scaladsl.Source
import smith.application.Calls.*
import smith.domain.*

import java.time.Instant
import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContext, Future}

/** What was said and answered in a meeting, read for its record and removed with it. */
final class Library(client: ComponentClient, views: ViewClient):

  // A row follows what it is made from a moment later. What has no row yet is read where it is kept,
  // so that nothing is missing from a record that will not be asked for again.

  def words(meeting: Meeting): Map[Int, Option[String]] =
    val rows = views
      .forView(UtteranceRows)
      .where(sql"payload::jsonb->>'meeting' = ${meeting.id}", Library.Most)
      .map(u => u.number -> u.words)
      .toMap
    meeting.utterances
      .filter(_.kind != UtteranceKind.ClaimCode)
      .map(u => u.number -> rows.getOrElse(u.number, client.words(meeting.id, u.number)))
      .toMap

  def answers(meeting: Meeting): String => Answer =
    val rows = views
      .forView(AnswerRows)
      .where(sql"payload::jsonb->>'meeting' = ${meeting.id}", Library.Most)
      .filter(_.text.isDefined)
      .map(a => a.question -> a)
      .toMap
    question => rows.getOrElse(question, client.answer(meeting.id, question))

  def said(meeting: Meeting): Int => String =
    val rows = views
      .forView(SaidRows)
      .where(sql"payload::jsonb->>'meeting' = ${meeting.id}", Library.Most)
      .map(s => s.number -> s.words)
      .toMap
    number =>
      rows
        .get(number)
        .orElse(
          client
            .forKeyValueEntity(Numbered(meeting.id, number))
            .call(SaidWords.get)
            .invoke()
            .map(_.words)
        )
        .getOrElse("")

  /**
   * What the smith says in a meeting after a number, in order and with none left out: a client that
   * opens this again with the last number it had has missed nothing.
   */
  def saying(meeting: String, from: Int): Source[SmithWords, NotUsed] =
    Source
      .fromMaterializer((materializer, _) => following(meeting, from)(using materializer.system))
      .mapMaterializedValue(_ => NotUsed)

  private def following(meeting: String, from: Int)(using
      system: ActorSystem
  ): Source[SmithWords, NotUsed] =
    given ExecutionContext = system.dispatcher
    Source
      .unfoldAsync(from) { last =>
        views
          .forView(SaidRows)
          .orderedAsync(
            sql"payload::jsonb->>'meeting' = $meeting AND (payload::jsonb->>'number')::int > $last",
            sql"(payload::jsonb->>'number')::int",
            100
          )
          .flatMap { rows =>
            val next = rows.zipWithIndex.takeWhile((row, i) => row.number == last + 1 + i).map(_._1)
            if next.nonEmpty then Future.successful(Some(next.last.number -> next))
            else after(200.millis)(Future.successful(Some(last -> Vector.empty)))
          }
      }
      .mapConcat(identity)

  /** Removes everything that was said, answered or shown, and ends what is left of the leaves. */
  def remove(meeting: Meeting, by: String, leaves: Leaves, at: Instant, clock: java.time.Clock) =
    LeaveEnder.end(meeting, client, leaves, clock)
    meeting.utterances.foreach { u =>
      client.forKeyValueEntity(Numbered(meeting.id, u.number)).call(UtteranceWords.remove).invoke()
    }
    meeting.said.foreach { s =>
      client.forKeyValueEntity(Numbered(meeting.id, s.number)).call(SaidWords.remove).invoke()
    }
    meeting.questions.foreach { q =>
      client.forKeyValueEntity(AnswerEntity.id(meeting.id, q.id)).call(AnswerEntity.remove).invoke()
    }
    // A person's own surface is theirs in every meeting: only what it shows of this one goes.
    meeting.questions.map(_.asker).distinct.foreach { asker =>
      val own = MeetingSurface.ofPerson(asker)
      if SurfaceSteerer
          .read(client, own)
          .flatMap(_.anchor)
          .exists(a => a.kind == "answer" && a.id.startsWith(meeting.id + "/"))
      then
        client
          .forEventSourcedEntity(EntityId(own))
          .call(MeetingSurface.move)
          .invoke(
            Move(shape = Some("presence"), clearAnchor = true, clearPending = true, at = at)
          ): Unit
    }
    if SurfaceSteerer.read(client, meeting.id).isDefined then
      client
        .forEventSourcedEntity(EntityId(meeting.id))
        .call(MeetingSurface.close)
        .invoke(Close(at)): Unit
    client
      .forEventSourcedEntity(EntityId(meeting.id))
      .call(MeetingEntity.remove)
      .invoke(Removal(by, at))

object Library:
  /** The most rows read of one meeting. What is past it is read where it is kept. */
  private val Most = 5000
