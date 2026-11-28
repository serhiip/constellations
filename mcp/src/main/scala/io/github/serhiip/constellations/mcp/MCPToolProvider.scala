package io.github.serhiip.constellations.mcp

import scala.jdk.CollectionConverters.*

import cats.data.Reader
import cats.{Applicative, Functor, Monad}
import cats.effect.kernel.Sync
import cats.effect.std.Dispatcher
import cats.syntax.all.*

import io.circe.syntax.*
import io.modelcontextprotocol.json.McpJsonMapper
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.server.{McpServerFeatures, McpStatelessServerFeatures}
import io.modelcontextprotocol.spec.McpSchema
import org.typelevel.log4cats.{LoggerFactory, StructuredLogger}
import org.typelevel.otel4s.metrics.Meter
import org.typelevel.otel4s.trace.Tracer
import reactor.core.publisher.Mono
import tools.jackson.databind.json.JsonMapper

import io.github.serhiip.constellations.ToolDispatcher
import io.github.serhiip.constellations.common.Codecs.given
import io.github.serhiip.constellations.common.Observability.*
import io.github.serhiip.constellations.common.{FunctionCall, FunctionDeclaration, Schema, Struct}

trait MCPToolProvider[F[_]]:
  def create(toolDispatcher: ToolDispatcher[F]): F[List[MCPToolProvider.AsyncToolSpecification]]
  def createStateless(toolDispatcher: ToolDispatcher[F]): F[List[MCPToolProvider.StatelessAsyncToolSpecification]]

object MCPToolProvider:
  type AsyncToolSpecification          = McpServerFeatures.AsyncToolSpecification
  type StatelessAsyncToolSpecification = McpStatelessServerFeatures.AsyncToolSpecification

  final case class Config(jsonMapper: McpJsonMapper)

  def apply[F[_]: Sync: Tracer: LoggerFactory: Meter](dispatcher: Dispatcher[F]): Reader[Config, F[MCPToolProvider[F]]] =
    Reader: config =>
      for
        given StructuredLogger[F] <- LoggerFactory[F].create
        bridge                    <- ReactorBridge[F](dispatcher)
      yield traced(core[F](bridge, config))

  def core[F[_]: Applicative](bridge: ReactorBridge[F], config: MCPToolProvider.Config): MCPToolProvider[F] =
    FromToolDispatcher[F](config, bridge)

  def traced[F[_]: Monad: Tracer](delegate: MCPToolProvider[F])(using StructuredLogger[F]): MCPToolProvider[F] = new:
    def create(toolDispatcher: ToolDispatcher[F]): F[List[AsyncToolSpecification]] =
      trace("create", delegate.create(toolDispatcher))

    def createStateless(toolDispatcher: ToolDispatcher[F]): F[List[StatelessAsyncToolSpecification]] =
      trace("create-stateless", delegate.createStateless(toolDispatcher))

    private def trace[A](spanName: String, generate: F[List[A]]): F[List[A]] =
      Tracer[F]
        .span("mcp-tool-provider", spanName)
        .logged: logger =>
          for
            _     <- logger.trace("Generating MCP tool specifications from tool dispatcher")
            tools <- generate
            _     <- logger.trace(s"Generated ${tools.size} MCP tool specifications")
          yield tools

  val defaultConfig: Config = Config(JacksonMcpJsonMapper(JsonMapper.builder().build()))

  private final class FromToolDispatcher[F[_]: Functor](config: Config, bridge: ReactorBridge[F]) extends MCPToolProvider[F]:
    def create(toolDispatcher: ToolDispatcher[F]): F[List[AsyncToolSpecification]] =
      toolDispatcher.getFunctionDeclarations.map(_.map(toAsyncToolSpecification(toolDispatcher, config.jsonMapper)))

    def createStateless(toolDispatcher: ToolDispatcher[F]): F[List[StatelessAsyncToolSpecification]] =
      toolDispatcher.getFunctionDeclarations.map(_.map(toStatelessAsyncToolSpecification(toolDispatcher, config.jsonMapper)))

    private def toAsyncToolSpecification(toolDispatcher: ToolDispatcher[F], jsonMapper: McpJsonMapper)(
        declaration: FunctionDeclaration
    ): AsyncToolSpecification =
      McpServerFeatures.AsyncToolSpecification
        .builder()
        .tool(toMcpTool(declaration, jsonMapper))
        .callHandler((_, request) => dispatch(toolDispatcher, declaration)(request))
        .build()

    private def toStatelessAsyncToolSpecification(toolDispatcher: ToolDispatcher[F], jsonMapper: McpJsonMapper)(
        declaration: FunctionDeclaration
    ): StatelessAsyncToolSpecification =
      McpStatelessServerFeatures.AsyncToolSpecification
        .builder()
        .tool(toMcpTool(declaration, jsonMapper))
        .callHandler((_, request) => dispatch(toolDispatcher, declaration)(request))
        .build()

    private def dispatch(toolDispatcher: ToolDispatcher[F], declaration: FunctionDeclaration)(
        request: McpSchema.CallToolRequest
    ): Mono[McpSchema.CallToolResult] =
      val args = Option(request.arguments()).fold(Map.empty)(_.asScala.toMap)
      val call = FunctionCall(declaration.name, Struct.fromMap(args), None)
      bridge
        .toMono(toolDispatcher.dispatch(call).map(toCallToolResult))
        .onErrorResume(error => Mono.just(toErrorResult(error)))

    private def toMcpTool(declaration: FunctionDeclaration, jsonMapper: McpJsonMapper): McpSchema.Tool =
      val builder = McpSchema.Tool.builder().name(declaration.name)
      declaration.description.foreach(builder.description)
      val schema  = declaration.parameters.getOrElse(Schema.obj())
      builder.inputSchema(jsonMapper, schema.asJson.noSpaces)
      builder.build()

    private def toCallToolResult(result: ToolDispatcher.Result): McpSchema.CallToolResult =
      result match
        case ToolDispatcher.Result.Response(response) =>
          McpSchema.CallToolResult.builder().addTextContent(response.response.asJson.noSpaces).isError(false).build()
        case ToolDispatcher.Result.HumanInTheLoop     =>
          McpSchema.CallToolResult.builder().addTextContent("Human input is required to continue.").isError(true).build()

    private def toErrorResult(error: Throwable): McpSchema.CallToolResult =
      McpSchema.CallToolResult.builder().addTextContent(error.getMessage).isError(true).build()
