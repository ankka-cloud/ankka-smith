package smith.application

import ankka.agent.*
import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*
import smith.application.Calls.*
import smith.domain.*
import org.slf4j.LoggerFactory

import java.time.Duration as JavaDuration
import java.util.concurrent.{Executors, TimeoutException}
import scala.concurrent.duration.{DurationInt, DurationLong, FiniteDuration}
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.util.control.NonFatal

/** An utterance to work on. It names what was said and holds none of it: this is journalled. */
final case class ToWorkOn(meeting: String, utterance: String, question: String, judge: Judging)

enum Judging:
  case No, AsFollowUp, AsAny

final case class Working(
    on: Option[ToWorkOn] = None,
    why: Why = Why.NoTime,
    ended: Boolean = false
)

/** One question, from its utterance to its answer or to the end of the time it has. */
final class QuestionWorkflow(
    context: WorkflowContext,
    wiring: Wiring,
    flows: QuestionFlows,
    agents: SmithAgents,
    judges: AddressingJudges
) extends Workflow[Working]:

  def emptyState: Working = Working()

  override def settings: WorkflowSettings =
    WorkflowSettings.builder
      .defaultStepTimeout(20.seconds)
      .stepTimeout(flows.answer, wiring.answerLimit)
      .defaultRecovery(RecoverStrategy.maxRetries(2).failoverTo(flows.unanswered))
      .stepRecovery(flows.answer, RecoverStrategy.maxRetries(0).failoverTo(flows.unanswered))
      .stepRecovery(flows.judge, RecoverStrategy.maxRetries(0).failoverTo(flows.quiet))
      .stepRecovery(flows.unanswered, RecoverStrategy.maxRetries(10))
      .build

  private def client = context.componentClient
  private def on     = currentState.on.get
  private def now    = wiring.clock.instant()

  def start(work: ToWorkOn): Effect[Done] =
    if currentState.on.isDefined then effects.reply(Done)
    else
      val first = if work.judge == Judging.No then flows.answer.ref else flows.judge.ref
      effects.updateState(Working(Some(work))).transitionTo(first).thenReply(Done)

  def ended: Effect[Boolean] = effects.reply(currentState.ended)

  /**
   * How long is left to work an answer out: the limit is of the whole question, from when it was
   * said, and the askings about who may hear the answer come out of it.
   */
  private def left(u: Utterance): FiniteDuration =
    val until = u.heard.plusMillis((wiring.answerLimit - wiring.askingsWithin).toMillis)
    JavaDuration.between(now, until).toMillis.millis

  /**
   * What was said. Its words are kept just after it is heard, so a service stopped between the two
   * has them only if the venue sends them again: they are waited for, and not for ever.
   */
  private def wordsOf(u: Utterance, within: FiniteDuration): Option[String] =
    val until = within.fromNow
    Iterator
      .continually {
        val kept = client
          .forKeyValueEntity(Numbered(on.meeting, u.number))
          .call(UtteranceWords.get)
          .invoke()
        val done = kept.words.isDefined || kept.takenBack || until.isOverdue()
        if !done then Thread.sleep(200)
        (done, kept.words)
      }
      .collectFirst { case (true, words) => words }
      .flatten

  private def end: StepEffect = stepEffects.updateState(currentState.copy(ended = true)).thenEnd

  /** Whether the smith is asked, where its name was not said. */
  def judgeStep(): StepEffect =
    val meeting = client.meeting(on.meeting)
    val said    = meeting.utterance(on.utterance).flatMap { u =>
      wordsOf(u, 5.seconds).map(words => (u, words))
    }
    said match
      case None             => end
      case Some((u, words)) =>
        val last = meeting.answers
          .findLast(a => meeting.question(a.question).exists(q => u.subject.contains(q.asker)))
          .flatMap(a => client.answer(on.meeting, a.question).text)
        val verdict = client
          .forAgent(SessionId(s"${on.meeting}/${on.question}/judge"))
          .call(judges.judge)
          .invoke(ToJudge(words, last, on.judge == Judging.AsFollowUp))
        if Spoken.words(verdict).headOption.contains("yes") then
          client.act(on.meeting, Act.JudgedAsked(on.utterance, now)): Unit
          stepEffects.thenTransitionTo(flows.answer.ref)
        else end

  def quietStep(): StepEffect = end

  def answerStep(): StepEffect =
    try answered()
    catch
      case NonFatal(e) if !e.isInstanceOf[TimeoutException] =>
        QuestionWorkflow.log.warn("{} of {} could not be answered", on.question, on.meeting, e)
        unanswered(Why.DidNotWork)

  private def answered(): StepEffect =
    val meeting  = client.meeting(on.meeting)
    val question = meeting.question(on.question).getOrElse(sys.error("the question was not asked"))
    val before   = Record.context(meeting, on.question)
    val answers  = client.forKeyValueEntity(AnswerEntity.id(on.meeting, on.question))
    val first    = answers
      .call(AnswerEntity.begin)
      .invoke(Begin(on.meeting, on.question, question.asker, before.flatMap(_._2)))
    // Begun before, so the smith was restarted in the middle of it.
    val asked = meeting.utterance(question.utterance)
    val words = if first then asked.flatMap(u => wordsOf(u, left(u))) else None
    if words.isEmpty then unanswered(Why.NoTime)
    else
      // The agent is let go of when the time is up. What it reads after that answers nothing.
      val working = Future {
        client
          .forAgent(SessionId(s"${on.meeting}/${on.question}"))
          .call(agents.answer)
          .invoke(
            Ask_(
              on.meeting,
              on.question,
              question.asker,
              meeting.nameOf(question.asker),
              words.get,
              said(meeting, before)
            )
          )
      }(using QuestionWorkflow.threads)
      val reply = SmithAgent.parse(Await.result(working, left(asked.get).max(0.seconds)))
      val basis = client.answer(on.meeting, on.question).basis
      val gone  = !client.meeting(on.meeting).presence.isPresent(question.asker)
      if reply.kind == ReplyKind.AsksForChange then unanswered(Why.AsksForChange)
      else if gone && (basis.isEmpty || reply.kind != ReplyKind.Answers) then
        unanswered(Why.AskerLeft)
      else if basis.isEmpty then
        unanswered(if basis.failed.nonEmpty then Why.ReadingsFailed else Why.NothingReadable)
      else
        answers.call(AnswerEntity.write).invoke(QuestionWorkflow.text(reply, basis)): Unit
        stepEffects.thenTransitionTo(flows.give.ref)

  /** What was said before, as the model is shown it. */
  private def said(meeting: Meeting, before: Vector[(Utterance, Option[String])]): Vector[String] =
    before.flatMap { (utterance, answered) =>
      val who   = utterance.subject.fold("Somebody")(meeting.nameOf)
      val words = client.words(on.meeting, utterance.number).map(w => s"$who: $w")
      val reply = answered.flatMap(q => client.answer(on.meeting, q).text)
      words.toVector ++ reply.map(r => s"${wiring.spoken}: $r")
    }

  private def unanswered(why: Why): StepEffect =
    stepEffects.updateState(currentState.copy(why = why)).thenTransitionTo(flows.unanswered.ref)

  def giveStep(): StepEffect =
    val reader = Reader(wiring.readings(context.leaves), wiring.clock)
    Disclosing(client, reader, wiring.askingsWithin).settle(on.meeting, on.question) {
      (_, audience, how) =>
        Act.Give(on.question, audience, how, now)
    }
    end

  def unansweredStep(): StepEffect =
    // A meeting that was removed has nobody left to tell.
    if client.meetingIfAny(on.meeting).isDefined then
      client.act(on.meeting, Act.Unanswered(on.question, currentState.why, now)): Unit
    end

object QuestionWorkflow:

  private val threads: ExecutionContext =
    ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())

  private val log = LoggerFactory.getLogger(classOf[QuestionWorkflow])

  /**
   * What is said: the model's words, or that the smith does not know with what it read. What could
   * not be read is named here and not left to the model.
   */
  def text(reply: Reply, basis: Basis): String =
    val answered = basis.answered.map(_.what).distinct
    val missed   = basis.failed.map(_.what).distinct.filterNot(answered.contains)
    val told     = reply.kind match
      case ReplyKind.Answers => reply.text
      case _                 => s"I do not know. I read ${answered.mkString(", ")}."
    if missed.isEmpty then told else s"$told I could not read ${missed.mkString(", ")}."

final class QuestionFlows(wiring: Wiring, agents: SmithAgents, judges: AddressingJudges)
    extends Workflow.Companion[QuestionWorkflow, Working](
      ComponentId("question"),
      Codecs.serializer[Working]("question-working")
    ):
  given Serializer[ToWorkOn] = Codecs.serializer[ToWorkOn]("question-to-work-on")

  def create(context: WorkflowContext) =
    new QuestionWorkflow(context, wiring, this, agents, judges)

  val judge      = step("judge")(_.judgeStep())
  val quiet      = step("quiet")(_.quietStep())
  val answer     = step("answer")(_.answerStep())
  val give       = step("give")(_.giveStep())
  val unanswered = step("unanswered")(_.unansweredStep())
  val start      = command("start")(_.start)
  val ended      = command("ended")(_.ended)
