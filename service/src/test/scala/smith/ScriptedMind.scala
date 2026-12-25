package smith

import ankka.agent.*

import java.util.concurrent.atomic.AtomicInteger
import scala.collection.mutable

/**
 * The model of a test. A script says which tools a question makes it use, and how it answers from
 * what they gave; the answer is made of what the tools returned, so nothing it says was put there
 * by the test alone.
 */
final class ScriptedMind:

  final case class Script(
      words: String,
      calls: String => Vector[(String, Json)],
      reply: Vector[String] => String,
      beforeCalls: () => Unit,
      beforeReply: () => Unit
  )

  val provider: TestModelProvider = TestModelProvider()
  private val ids                 = AtomicInteger()
  private val scripts             = mutable.ArrayBuffer.empty[Script]

  /** What the judge says of an utterance: whether the smith is asked. */
  @volatile var judges: String => Boolean = _ => false

  def clear(): Unit =
    provider.reset()
    synchronized(scripts.clear())
    judges = _ => false
    provider.respondWhen(judging)(r =>
      ModelResponse(if judges(asked(r)) then "yes" else "no")
    ): Unit
    provider.respondWhen(r => !judging(r))(answer): Unit

  /** A question that holds these words is answered with these tools. The last script wins. */
  def on(words: String, calls: (String, Json)*)(
      reply: Vector[String] => String,
      beforeCalls: => Unit = (),
      beforeReply: => Unit = ()
  ): Unit =
    add(Script(words, _ => calls.toVector, reply, () => beforeCalls, () => beforeReply))

  /** As `on`, choosing the tools from everything the model was shown for the question. */
  def onShown(words: String)(calls: String => Vector[(String, Json)])(
      reply: Vector[String] => String
  ): Unit = add(Script(words, calls, reply, () => (), () => ()))

  private def add(script: Script): Unit = synchronized(scripts.prepend(script)): Unit

  def judged: Int = provider.requests.count(judging)

  /** What the model was shown for a question. */
  def shownFor(words: String): Option[String] =
    provider.requests.filterNot(judging).map(first).findLast(_.contains(words))

  private def judging(request: ModelRequest) =
    request.systemMessage.exists(_.contains("Reply with one word"))

  private def first(request: ModelRequest): String =
    request.messages
      .collectFirst { case ChatMessage.User(content) =>
        content.collect { case MessageContent.Text(text) => text }.mkString
      }
      .getOrElse("")

  private def asked(request: ModelRequest): String = first(request).split("asks: ").last

  private def answer(request: ModelRequest): ModelResponse =
    val question = asked(request)
    val script   = synchronized(scripts.find(s => question.contains(s.words)))
    val results  = request.messages.collect { case ChatMessage.ToolResults(r) => r }.flatten
    script match
      case None    => ModelResponse("""{"kind":"does-not-know","text":""}""")
      case Some(s) =>
        val wanted = if results.isEmpty then s.calls(first(request)) else Vector.empty
        if wanted.nonEmpty then
          s.beforeCalls()
          val calls =
            wanted.map((name, args) => ToolCall(s"t-${ids.incrementAndGet()}", name, args))
          ModelResponse("", toolCalls = calls, stopReason = StopReason.ToolUse)
        else
          s.beforeReply()
          ModelResponse(s.reply(results.map(_.content).toVector))

object ScriptedMind:

  def answers(text: String): String =
    Json.obj("kind" -> Json.str("answers"), "text" -> Json.str(text)).render
  val doesNotKnow: String   = """{"kind":"does-not-know","text":""}"""
  val asksForChange: String = """{"kind":"asks-for-change","text":""}"""

  /** What a tool gave, without the marks around it. */
  def content(result: String): String =
    result.split("<content>\n").last.split("\n</content>").head

  /** Each service in what the tools gave, with its status and since when. */
  def statuses(results: Vector[String]): String =
    def one(json: Json) =
      for name <- json("name").flatMap(_.asString); is <- json("lifecycle").flatMap(_.asString)
      yield s"$name is $is since ${json("since").flatMap(_.asString).getOrElse("?")}"
    val found = results.map(content).flatMap(c => Json.parse(c).toOption).flatMap {
      case Json.Arr(all) => all.flatMap(one)
      case json          => one(json).toVector
    }
    if found.isEmpty then doesNotKnow else answers(found.mkString("", ", ", "."))
