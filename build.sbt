import Dependencies.*
import ReleaseTransformations.*

inThisBuild(
  List(
    organization := "io.github.serhiip",
    homepage     := Some(uri("https://github.com/serhiip/constellations")),
    licenses     := List(License.MIT),
    scmInfo      := Some(
      ScmInfo(
        browseUrl = uri("https://github.com/serhiip/constellations"),
        connection = "scm:git:https://github.com/serhiip/constellations.git",
        devConnection = Some("scm:git:git@github.com:serhiip/constellations.git")
      )
    ),
    developers   := List(
      Developer(
        id = "serhiip",
        name = "Serhii P",
        email = "serhiip@github.com",
        url = uri("https://github.com/serhiip")
      )
    )
  )
)

ThisBuild / scalaVersion      := "3.7.1"
ThisBuild / semanticdbEnabled := true

ThisBuild / versionScheme := Some("early-semver")

// Route releases to local staging, and snapshots directly to the new Central Portal
ThisBuild / publishTo := {
  val centralSnapshots = "https://central.sonatype.com/repository/maven-snapshots/"
  if (isSnapshot.value) Some("central-snapshots" at centralSnapshots)
  else localStaging.value
}

ThisBuild / pgpPassphrase := sys.env.get("PGP_PASSPHRASE").map(_.toArray)

// sbt-release plugin defines these at project scope via projectSettings, so ThisBuild is overridden.
// Must be applied to each published project at project scope to take effect.
lazy val commonReleaseSettings = Seq[Setting[?]](
  releasePublishArtifactsAction := PgpKeys.publishSigned.value,
  releaseVersionBump            := sbtrelease.Version.Bump.Next,
  releaseIgnoreUntrackedFiles   := true,
  releaseProcess                := Seq[ReleaseStep](
    checkSnapshotDependencies,
    inquireVersions,
    runClean,
    runTest,
    setReleaseVersion,
    commitReleaseVersion,
    tagRelease,
    publishArtifacts,
    releaseStepCommandAndRemaining("sonaRelease"),
    setNextVersion,
    commitNextVersion,
    pushChanges
  )
)

lazy val syncApiDocs = taskKey[Unit]("Sync generated unidoc into website/static/api")

lazy val root = (project in file("."))
  .settings(commonReleaseSettings)
  .settings(
    name           := "constellations",
    publish / skip := true
  )
  .aggregate(
    `constellations-common`,
    `constellations-core`,
    `constellations-openrouter`,
    `constellations-openrouter-schema`,
    `constellations-google-genai`,
    `constellations-gcp-rag-engine`,
    `constellations-bedrock`,
    `constellations-mcp`,
    `constellations-typesafe-ai`,
    `constellations-examples`,
    docs
  )

lazy val `constellations-common` = (project in file("common"))
  .settings(commonReleaseSettings)
  .settings(
    name         := "constellations-common",
    scalaVersion := "3.3.8",
    libraryDependencies ++= Dependencies.constellationsCommon
  )

lazy val `constellations-core` = (project in file("core"))
  .settings(commonReleaseSettings)
  .settings(
    name := "constellations-core",
    libraryDependencies ++= Dependencies.constellationsCore
  )
  .dependsOn(`constellations-common`)

lazy val `constellations-openrouter` = (project in file("openrouter"))
  .settings(commonReleaseSettings)
  .settings(
    name := "constellations-openrouter",
    libraryDependencies ++= Dependencies.constellationsOpenRouter,
    scalacOptions += "-Xmax-inlines:100"
  )
  .dependsOn(`constellations-core`, `constellations-openrouter-schema`)

lazy val `constellations-openrouter-schema` = (project in file("openrouter-schema"))
  .enablePlugins(OpenApiCodegenPlugin)
  .settings(commonReleaseSettings)
  .settings(
    name                    := "constellations-openrouter-schema",
    openApiSpecs            := Seq(
      OpenApiSpec(
        name = "OpenRouter",
        source = OpenApiSource.FromUrl("https://openrouter.ai/openapi.json"),
        packageName = "io.github.serhiip.constellations.openrouter.schema",
        // Published examples disagree with the spec: ListEndpointsResponse omits required
        // PublicEndpoint.native_tools, Model omits required endpoints, and PublicZdrEndpoint
        // sets required throughput_last_30m to null. The model list examples embed that Model.
        exampleExclusions = Set(
          "ListEndpointsResponse",
          "Model",
          "ModelsListResponse",
          "ModelsListResponseData",
          "PublicZdrEndpoint"
        ),
        options = GeneratorOptions(fieldNaming = FieldNaming.CamelCase)
      )
    ),
    // Generated OpenAPI types explode Scaladoc (hundreds of MB). Central still requires a
    // -javadoc.jar, so publish an empty one; sources remain available for IDE navigation.
    Compile / doc / sources := Nil,
    libraryDependencies ++= Dependencies.constellationsOpenRouterSchema,
    scalacOptions ++= Seq("-Xmax-inlines:256", "-Wconf:src=src_managed/.*:s")
  )

lazy val `constellations-google-genai` = (project in file("google-genai"))
  .settings(commonReleaseSettings)
  .settings(
    name := "constellations-google-genai",
    libraryDependencies ++= Dependencies.constellationsGoogleGenai
  )
  .dependsOn(`constellations-core`)

lazy val `constellations-gcp-rag-engine` = (project in file("gcp-rag-engine"))
  .settings(commonReleaseSettings)
  .settings(
    name := "constellations-gcp-rag-engine",
    libraryDependencies ++= Dependencies.constellationsGcpRagEngine
  )
  .dependsOn(`constellations-core`)

lazy val `constellations-bedrock` = (project in file("bedrock"))
  .settings(commonReleaseSettings)
  .settings(
    name := "constellations-bedrock",
    libraryDependencies ++= Dependencies.constellationsBedrock
  )
  .dependsOn(`constellations-core`)

lazy val `constellations-mcp` = (project in file("mcp"))
  .settings(commonReleaseSettings)
  .settings(
    name         := "constellations-mcp",
    scalaVersion := "3.3.8",
    libraryDependencies ++= Dependencies.constellationsMcp,
    Test / fork  := true,
    Test / javaOptions += "-Dcats.effect.trackFiberContext=true"
  )
  .dependsOn(`constellations-common`)

lazy val `constellations-typesafe-ai` = (project in file("typesafe-ai"))
  .settings(commonReleaseSettings)
  .settings(
    name         := "constellations-typesafe-ai",
    scalaVersion := "3.9.0",
    libraryDependencies ++= Dependencies.constellationsTypesafeAi,
    // Scala 3.9 deprecates -Xfatal-warnings (emitted by tpolecat); replace with -Werror.
    scalacOptions --= Seq("-Xfatal-warnings"),
    scalacOptions += "-Werror"
  )
  .dependsOn(`constellations-common`)

lazy val `constellations-examples` = (project in file("examples"))
  .settings(
    name               := "constellations-examples",
    scalaVersion       := "3.9.0",
    libraryDependencies ++= Dependencies.logging ++ Dependencies.logback ++ Dependencies.googleCloudNio ++ Dependencies.awsSignin ++ Dependencies.otelExporterOtlp,
    publish / skip     := true,
    // McpTraceGapExample reads this while constructing its IORuntime. Unforked `run` ignores javaOptions.
    run / fork         := true,
    run / connectInput := true,
    run / javaOptions += "-Dcats.effect.trackFiberContext=true",
    // Scala 3.9 deprecates -Xfatal-warnings (emitted by tpolecat); replace with -Werror.
    scalacOptions --= Seq("-Xfatal-warnings"),
    scalacOptions += "-Werror"
  )
  .dependsOn(
    `constellations-core`,
    `constellations-google-genai`,
    `constellations-gcp-rag-engine`,
    `constellations-openrouter`,
    `constellations-openrouter-schema`,
    `constellations-bedrock`,
    `constellations-mcp`,
    `constellations-typesafe-ai`
  )

lazy val docs = project
  .in(file("docs"))
  .settings(
    name                                       := "constellations-docs",
    moduleName                                 := "constellations-docs",
    // 3.10+ Scaladoc dropped the broken jQuery SPA intercept, so sidebar links work again.
    scalaVersion                               := "3.10.1",
    publish / skip                             := true,
    // mdoc emits `$doc.binder(x)` as a non-Unit statement; keep -Werror for everything else.
    tpolecatExcludeOptions ++= Set(
      org.typelevel.scalacoptions.ScalacOptions.warnUnusedLocals,
      org.typelevel.scalacoptions.ScalacOptions.warnNonUnitStatement,
      org.typelevel.scalacoptions.ScalacOptions.warnValueDiscard
    ),
    // Scala 3.9+ deprecates -Xfatal-warnings (emitted by tpolecat); replace with -Werror.
    scalacOptions --= Seq("-Xfatal-warnings"),
    scalacOptions += "-Werror",
    // Docs Scala is ahead of library modules; mdoc typechecks snippets against 3.10 and
    // trips on ArrowAssoc `->` deprecations still present in 3.7 sources.
    scalacOptions += "-Wconf:cat=deprecation:s",
    mdocIn                                     := baseDirectory.value / "src" / "main" / "mdoc",
    mdocOut                                    := baseDirectory.value / ".." / "website" / "docs",
    mdocVariables                              := Map(
      "VERSION"       -> version.value,
      "SCALA_VERSION" -> scalaVersion.value
    ),
    // Scaladoc configuration - exclude non-library projects
    ScalaUnidoc / unidoc / unidocProjectFilter :=
      inProjects(
        `constellations-common`,
        `constellations-core`,
        `constellations-openrouter`,
        `constellations-openrouter-schema`,
        `constellations-google-genai`,
        `constellations-gcp-rag-engine`,
        `constellations-typesafe-ai`
      ),
    syncApiDocs                                := Def.uncached {
      val _           = (Compile / unidoc).value
      val generated   = (ScalaUnidoc / unidoc / target).value
      val destination = baseDirectory.value / ".." / "website" / "static" / "api"
      IO.delete(destination)
      IO.createDirectory(destination)
      IO.copyDirectory(generated, destination)
    },
    cleanFiles += (baseDirectory.value / ".." / "website" / "static" / "api"),
    // Docusaurus tasks
    docusaurusCreateSite                       := docusaurusCreateSite.dependsOn(mdoc.toTask(""), syncApiDocs).value,
    docusaurusPublishGhpages                   := docusaurusPublishGhpages.dependsOn(mdoc.toTask(""), syncApiDocs).value
  )
  .enablePlugins(MdocPlugin, DocusaurusPlugin, ScalaUnidocPlugin)
  .dependsOn(
    `constellations-common`,
    `constellations-core`,
    `constellations-openrouter`,
    `constellations-openrouter-schema`,
    `constellations-google-genai`,
    `constellations-gcp-rag-engine`,
    `constellations-typesafe-ai`
  )
