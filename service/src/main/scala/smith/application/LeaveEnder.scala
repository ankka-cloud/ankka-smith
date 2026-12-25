package smith.application

import ankka.core.*
import ankka.sdk.*
import smith.application.Calls.*
import smith.domain.*

import java.time.Clock

/** Ends the leaves nobody present gave. Until ankka has ended one, its event is delivered again. */
final class LeaveEnder(context: ConsumerContext, wiring: Wiring)
    extends Consumer[MeetingEvent, Nothing]:

  def onMessage(event: MeetingEvent): Effect =
    event match
      case _: (MeetingEvent.SeatLeft | MeetingEvent.ClaimRefused | MeetingEvent.ClaimRanOut |
            MeetingEvent.Ended) =>
        context.componentClient
          .meetingIfAny(messageContext.subject)
          .foreach(LeaveEnder.end(_, context.componentClient, context.leaves, wiring.clock))
      case _ => ()
    effects.done()

object LeaveEnder:

  /** Ends every leave of the meeting's that is to be ended. Throws where ankka does not answer. */
  def end(meeting: Meeting, client: ComponentClient, leaves: Leaves, clock: Clock): Unit =
    meeting.toEnd.foreach { leave =>
      endOne(leave, leaves)
      client.act(meeting.id, Act.LeaveEnded(leave, clock.instant())): Unit
    }
    // A leave given just before the meeting ended, whose claim nobody read again.
    if meeting.ended.isDefined then
      meeting.claims.filter(_.state == ClaimState.LeaveAsked).foreach { claim =>
        leaves.outcome(claim.leaveCode) match
          case LeaveOutcome.Given(leave, _, _) => endOne(leave, leaves)
          case _                               => ()
      }

  /** A leave its person ended, or that ran out, is ended already. */
  def endOne(leave: String, leaves: Leaves): Unit =
    try leaves.end(leave)
    catch case _: ankka.sdk.LeaveRefused => ()

final class LeaveEnders(wiring: Wiring)
    extends Consumer.Companion[LeaveEnder, MeetingEvent, Nothing](
      componentId = ComponentId("leave-ender"),
      source = ChangeSource.eventsOf(MeetingEntity)
    ):
  def create(context: ConsumerContext) = new LeaveEnder(context, wiring)
