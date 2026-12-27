val ankkaVersion   = "0.23.0"
val surfaceVersion = "0.3.0"

ThisBuild / scalaVersion := "3.9.0"
ThisBuild / resolvers += "ankka" at "https://maven.ankka.cloud"

lazy val smith = project
  .in(file("."))
  .enablePlugins(JavaAppPackaging, DockerPlugin)
  .settings(
    name := "smith",
    scalacOptions ++= Seq(
      "-deprecation",
      "-feature",
      "-Wunused:all",
      "-java-output-version",
      "21"
    ),
    // A warning fails the build in CI and only shows on a developer's machine.
    scalacOptions ++= sys.env.get("CI").filter(_.nonEmpty).map(_ => "-Werror"),
    libraryDependencies ++= Seq(
      "cloud.ankka"   %% "ankka-sdk"            % ankkaVersion,
      "cloud.ankka"   %% "ankka-runtime"        % ankkaVersion,
      "cloud.ankka"   %% "ankka-http"           % ankkaVersion,
      "cloud.ankka"   %% "ankka-agent"          % ankkaVersion,
      "cloud.ankka"   %% "ankka-auth-oidc"      % ankkaVersion,
      "cloud.ankka"   %% "ankka-telemetry-otlp" % ankkaVersion,
      "cloud.ankka"   %% "ankka-surface"        % surfaceVersion,
      "cloud.ankka"   %% "ankka-testkit"        % ankkaVersion % Test,
      "org.scalameta" %% "munit"                % "1.3.7"      % Test
    ),
    // ankka-surface 0.3.0 was built against ankka 0.21.0, and sbt refuses to pick a newer one by
    // itself. That it runs on this version is what VerifyFirstSuite checks.
    libraryDependencySchemes ++= Seq("ankka-sdk", "ankka-runtime", "ankka-http", "ankka-core").map(
      "cloud.ankka" %% _ % VersionScheme.Always
    ),
    // The repository's one scalafmt configuration, which the commit hook reads too.
    scalafmtConfig      := baseDirectory.value / ".." / ".scalafmt.conf",
    Compile / mainClass := Some("smith.run"),

    // The test kit starts a throwaway Postgres in Docker. A forked JVM keeps its lifecycle out of
    // sbt's own process, and one suite at a time keeps the suites from competing for it.
    Test / fork              := true,
    Test / parallelExecution := false,
    Test / baseDirectory     := baseDirectory.value,

    version                   := sys.env.getOrElse("SERVICE_VERSION", "0.1.0-SNAPSHOT"),
    Docker / packageName      := "smith",
    Docker / dockerRepository := sys.env.get("DOCKER_REPOSITORY"),
    Docker / version          := version.value.replace('+', '-'),
    dockerBuildxPlatforms     := sys.env
      .get("ANKKA_IMAGE_PLATFORMS")
      .toSeq
      .flatMap(_.split(','))
      .map(_.trim)
      .filter(_.nonEmpty),
    dockerBaseImage    := "eclipse-temurin:21-jre",
    dockerUpdateLatest := true,
    dockerExposedPorts := Seq(9000)
  )
