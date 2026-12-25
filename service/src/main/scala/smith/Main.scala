package smith

import ankka.runtime.Ankka

@main def run(): Unit =
  val service = Ankka.service.start()

  sys.addShutdownHook(service.terminate())
  scala.concurrent.Await
    .result(service.whenTerminated, scala.concurrent.duration.Duration.Inf): Unit
