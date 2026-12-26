package smith.application

import ankka.sdk.{
  Leaves,
  LeavesUnavailable,
  ServiceIdentityMismatch,
  ServiceResponse,
  ServiceUnanswered,
  ServiceUnresolvable
}

import java.nio.charset.StandardCharsets.UTF_8

/** The installation, reached as a person under the leave they gave. */
class LeaveReadings(leaves: Leaves) extends Readings:

  def platform(leave: String, path: String): Reached =
    reached(leaves.acting(leave).controlPlane.get(path))

  def service(
      leave: String,
      project: String,
      name: String,
      method: String,
      path: String,
      body: Option[String]
  ): Reached = reached {
    leaves
      .acting(leave)
      .service(project, name)
      .request(method, path, body.map(_.getBytes(UTF_8)), body.map(_ => "application/json"))
  }

  private def reached(answer: => ServiceResponse): Reached =
    try
      val response = answer
      Reached.Answered(response.status, response.text)
    catch
      case refused: ankka.sdk.LeaveRefused => Reached.LeaveRefused(refused.reason)
      case away: LeavesUnavailable         => Reached.NoAnswer(away.reason)
      case away: ServiceUnresolvable       => Reached.NoAnswer(away.reason)
      case away: ServiceUnanswered         => Reached.NoAnswer(away.reason)
      case other: ServiceIdentityMismatch  => Reached.NoAnswer(other.detail)
