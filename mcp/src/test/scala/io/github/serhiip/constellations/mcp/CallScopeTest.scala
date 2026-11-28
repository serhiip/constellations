package io.github.serhiip.constellations.mcp

import cats.effect.std.Dispatcher
import cats.effect.{IO, IOLocal}
import cats.mtl.Local
import munit.CatsEffectSuite

import io.modelcontextprotocol.spec.McpSchema
import io.opentelemetry.api.trace.{Span => JSpan}
import io.opentelemetry.sdk.OpenTelemetrySdk
import org.typelevel.otel4s.oteljava.context.Context

import io.github.serhiip.constellations.ToolDispatcher

class CallScopeTest extends CatsEffectSuite:

  trait Probe[F[_]]:
    def ping(): F[String]

  final class ReportingProbe(local: IOLocal[Context]) extends Probe[IO]:
    def ping(): IO[String] =
      local.get.map(ctx => JSpan.fromContext(ctx.underlying).getSpanContext.getTraceId)

  test("javaContext installs the handler thread's Java span on the tool fiber") {
    IOLocal(Context.root).flatMap: local =>
      given Local[IO, Context] = local.asLocal[IO]
      Dispatcher.parallel[IO].use: dispatcher =>
        val provider = MCPToolProvider.core[IO](
          ReactorBridge.core[IO](dispatcher),
          MCPToolProvider.defaultConfig,
          CallScope.javaContext[IO]
        )
        for
          tools <- provider.create(ToolDispatcher.generate[IO](new ReportingProbe(local)))
          seen  <- callUnderParentSpan(tools.head)
        yield
          val (parentTraceId, body) = seen
          assert(body.contains(parentTraceId), clue = body)
  }

  test("CallScope.none leaves the tool fiber on the root context") {
    IOLocal(Context.root).flatMap: local =>
      Dispatcher.parallel[IO].use: dispatcher =>
        val provider =
          MCPToolProvider.core[IO](ReactorBridge.core[IO](dispatcher), MCPToolProvider.defaultConfig, CallScope.none[IO])
        for
          tools <- provider.create(ToolDispatcher.generate[IO](new ReportingProbe(local)))
          seen  <- callUnderParentSpan(tools.head)
        yield
          val (parentTraceId, body) = seen
          assert(!body.contains(parentTraceId), clue = s"parent=$parentTraceId body=$body")
  }

  private def callUnderParentSpan(spec: MCPToolProvider.AsyncToolSpecification): IO[(String, String)] =
    IO.blocking:
      val sdk = OpenTelemetrySdk.builder().build()
      try
        val parent = sdk.getTracer("call-scope").spanBuilder("parent").startSpan()
        val scope  = parent.makeCurrent()
        try
          val request = McpSchema.CallToolRequest("probe_ping", null)
          val result  = spec.callHandler().apply(null, request).block()
          val body    = result.content().get(0).asInstanceOf[McpSchema.TextContent].text()
          (parent.getSpanContext.getTraceId, body)
        finally
          scope.close()
          parent.end()
      finally
        val _ = sdk.shutdown()
