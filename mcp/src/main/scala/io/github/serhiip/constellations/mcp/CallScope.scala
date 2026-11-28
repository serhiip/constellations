package io.github.serhiip.constellations.mcp

import cats.arrow.FunctionK
import cats.mtl.Local
import cats.~>

import io.modelcontextprotocol.common.McpTransportContext
import io.modelcontextprotocol.spec.McpSchema
import io.opentelemetry.context.{Context => JContext}

import org.typelevel.otel4s.oteljava.context.Context

trait CallScope[F[_]]:
  def capture(transport: Option[McpTransportContext], request: McpSchema.CallToolRequest): F ~> F

object CallScope:
  def none[F[_]]: CallScope[F] = (_, _) => FunctionK.id[F]

  def javaContext[F[_]](using local: Local[F, Context]): CallScope[F] =
    (_, _) =>
      new (F ~> F):
        def apply[A](fa: F[A]): F[A] =
          local.scope(fa)(Context.wrap(JContext.current()))
