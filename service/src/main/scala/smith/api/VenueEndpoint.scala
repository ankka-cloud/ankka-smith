package smith.api

import ankka.agent.Json
import ankka.core.Codecs
import ankka.http.{Acl, EndpointClients, HttpEndpoint, HttpProblem, SseEvent}
import com.github.plokhotnyuk.jsoniter_scala.core.JsonValueCodec
import smith.application.*
import smith.application.Calls.*
import smith.domain.*

import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.time.Instant

final case class SeatBody(name: String)
final case class UtteranceBody(utterance: String, seat: String, at: Instant, words: String)
final case class VenueSeat(seat: String, name: String)
final case class VenueMeeting(id: String, ended: Option[Instant], seats: Vector[VenueSeat])

/**
 * What a venue calls. It is trusted to say which seat said what, and is told only what the smith
 * says to the meeting or to one seat.
 */
final class VenueEndpoint(clients: EndpointClients, wiring: Wiring, key: String)
    extends HttpEndpoint("/venue"):

  import VenueEndpoint.given

  private val expected = s"Bearer $key".getBytes(UTF_8)

  val acl: Acl = Acl.AllowIf(
    _.header("authorization").exists(sent => MessageDigest.isEqual(sent.getBytes(UTF_8), expected))
  )

  private val client  = clients.componentClient
  private val library = Library(client, clients.viewClient)
  private def now     = wiring.clock.instant()

  get("/meetings/{id}") { (id: String) =>
    val meeting = client.meeting(id)
    VenueMeeting(id, meeting.ended, meeting.seatsHere.map(s => VenueSeat(s.id, s.name)))
  }

  putBody("/meetings/{id}/seats/{seat}") { (id: String, seat: String, body: SeatBody) =>
    client.act(id, Act.SeatJoins(seat, body.name, now)): Unit
  }

  delete("/meetings/{id}/seats/{seat}") { (id: String, seat: String) =>
    client.act(id, Act.SeatLeaves(seat, now)): Unit
  }

  postBody("/meetings/{id}/utterances") { (id: String, body: UtteranceBody) =>
    if body.words.length > VenueEndpoint.Most then
      throw HttpProblem.badRequest(s"an utterance has at most ${VenueEndpoint.Most} characters")
    val said  = Said(body.utterance, body.seat, body.at, body.words)
    val heard = client.act(id, Act.Hear(said, wiring.manner, now)).utterance
    // The words of a claim code are kept nowhere.
    heard.filter(_.kind != UtteranceKind.ClaimCode).foreach { utterance =>
      client
        .forKeyValueEntity(Numbered(id, utterance.number))
        .call(UtteranceWords.keep)
        .invoke(body.words): Unit
    }
    ankka.http.Respond(Heard_(body.utterance), 202)
  }

  sseEvents("/meetings/{id}/said") { (id: String) =>
    val from = query.optional[Int]("after").getOrElse(0)
    val _    = client.meeting(id)
    library.saying(id, from).map(said => SseEvent.json("said", VenueEndpoint.event(said)))
  }

final case class Heard_(utterance: String)

object VenueEndpoint:
  /** The longest utterance, in characters. */
  val Most = 4000

  given JsonValueCodec[SeatBody]      = Codecs.make[SeatBody]
  given JsonValueCodec[UtteranceBody] = Codecs.make[UtteranceBody]
  given JsonValueCodec[VenueMeeting]  = Codecs.make[VenueMeeting]
  given JsonValueCodec[Heard_]        = Codecs.make[Heard_]

  /** `to` is the meeting, or the one seat a venue shows it to. */
  def event(said: SmithWords): Json =
    val fields = Vector(
      "number" -> Json.num(said.number.toDouble),
      "to"     -> said.seat.fold(Json.str("meeting"))(s => Json.obj("seat" -> Json.str(s))),
      "kind"   -> Json.str(said.kind),
      "words"  -> Json.str(said.words),
      "at"     -> Json.str(said.at.toString)
    ) ++ said.replyTo.map(r => "replyTo" -> Json.str(r))
    Json.obj(fields*)
