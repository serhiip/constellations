import sbt.*

object Dependencies {
  val catsEffectVersion      = "3.6.0"
  val otel4sVersion          = "1.0.0"
  // Matches the OpenTelemetry Java SDK version used by otel4s 1.0.0.
  val openTelemetryVersion   = "1.68.0"
  val munitCatsEffectVersion = "2.0.0"
  val munitVersion           = "1.0.0"
  val scalacheckVersion      = "1.18.1"
  val circeVersion           = "0.14.10"
  val http4sVersion          = "0.23.30"
  val catsRetryVersion       = "4.0.0"
  val log4catsCoreVersion    = "2.7.1"
  val log4catsSlf4jVersion   = "2.7.1"
  val fs2Version             = "3.11.0"

  val catsEffect = Seq(
    "org.typelevel"    %% "cats-effect"        % catsEffectVersion,
    "org.typelevel"    %% "cats-effect-kernel" % catsEffectVersion,
    "org.typelevel"    %% "cats-effect-std"    % catsEffectVersion,
    "org.typelevel"    %% "cats-mtl"           % "1.5.0",
    "com.github.cb372" %% "cats-retry"         % catsRetryVersion
  )

  val fs2 = Seq(
    "co.fs2" %% "fs2-core" % fs2Version,
    "co.fs2" %% "fs2-io"   % fs2Version
  )

  val otel4sCore = Seq("org.typelevel" %% "otel4s-core" % otel4sVersion)

  val otelExporterOtlp = Seq(
    "io.opentelemetry" % "opentelemetry-exporter-otlp" % openTelemetryVersion
  )

  val otel4s = Seq(
    "org.typelevel" %% "otel4s-oteljava"                 % otel4sVersion,
    "org.typelevel" %% "otel4s-oteljava-context-storage" % otel4sVersion,
    "org.typelevel" %% "otel4s-instrumentation-metrics"  % otel4sVersion
  )

  val logging = Seq(
    "org.typelevel" %% "log4cats-core"  % log4catsCoreVersion,
    "org.typelevel" %% "log4cats-slf4j" % log4catsSlf4jVersion
  )

  val logback = Seq(
    "ch.qos.logback" % "logback-classic" % "1.5.16"
  )

  val circe = Seq(
    "io.circe" %% "circe-core"    % circeVersion,
    "io.circe" %% "circe-generic" % circeVersion,
    "io.circe" %% "circe-parser"  % circeVersion
  )

  val http4s = Seq(
    "org.http4s" %% "http4s-circe"        % http4sVersion,
    "org.http4s" %% "http4s-ember-server" % http4sVersion,
    "org.http4s" %% "http4s-ember-client" % http4sVersion,
    "org.http4s" %% "http4s-dsl"          % http4sVersion
  )

  val testing = Seq(
    "org.typelevel"   %% "munit-cats-effect" % munitCatsEffectVersion % Test,
    "org.scalameta"   %% "munit"             % munitVersion           % Test,
    "org.scalameta"   %% "munit-scalacheck"  % munitVersion           % Test,
    "org.scalacheck"  %% "scalacheck"        % scalacheckVersion      % Test,
    "com.google.jimfs" % "jimfs"             % "1.3.0"                % Test
  )

  val googleGenai = Seq(
    "com.google.genai" % "google-genai" % "1.18.0"
  )

  val googleCloudAiplatform = Seq(
    "com.google.cloud" % "google-cloud-aiplatform" % "3.94.0"
  )

  val googleCloudNio = Seq(
    "com.google.cloud" % "google-cloud-nio" % "0.127.34"
  )

  val mcp = Seq(
    "io.modelcontextprotocol.sdk" % "mcp" % "1.1.1"
  )

  val awsBedrock = Seq(
    "software.amazon.awssdk" % "bedrockruntime" % "2.46.15"
  )

  val awsSignin = Seq(
    "software.amazon.awssdk" % "signin" % "2.46.15"
  )

  val mockito = Seq(
    "org.mockito" % "mockito-core" % "5.14.2" % Test
  )

  val constellationsCommon =
    catsEffect ++ otel4s ++ otel4sCore ++ logging ++ circe ++ testing

  val constellationsCore =
    fs2 ++ otel4s ++ testing

  val constellationsOpenRouter = http4s ++ circe ++ testing ++ logging ++ logback

  val constellationsOpenRouterSchema = circe ++ testing

  val constellationsGoogleGenai = googleGenai ++ testing

  val constellationsGcpRagEngine = googleCloudAiplatform ++ circe ++ googleCloudNio ++ testing ++ mockito

  val constellationsBedrock = awsBedrock ++ circe ++ testing

  val constellationsMcp = mcp ++ catsEffect ++ circe ++ testing

  val constellationsTypesafeAi = http4s ++ circe ++ testing ++ logging
}
