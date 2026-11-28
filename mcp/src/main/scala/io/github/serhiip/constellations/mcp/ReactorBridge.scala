package io.github.serhiip.constellations.mcp

import scala.annotation.unused
import scala.concurrent.ExecutionContext

import cats.{Applicative, Monad}
import cats.effect.Outcome
import cats.effect.kernel.{MonadCancel, Sync}
import cats.effect.std.Dispatcher
import cats.syntax.all.*

import org.typelevel.log4cats.StructuredLogger
import org.typelevel.otel4s.metrics.Meter
import reactor.core.publisher.Mono

import io.github.serhiip.constellations.common.Observability.Metrics as ComponentMetrics

trait ReactorBridge[F[_]]:
  def toMono[A](fa: F[A]): Mono[A]

object ReactorBridge:
  def apply[F[_]: Sync: Meter](dispatcher: Dispatcher[F])(using StructuredLogger[F]): F[ReactorBridge[F]] =
    CancellationReporter[F].map(bridge(dispatcher, _))

  def core[F[_]: Sync](dispatcher: Dispatcher[F]): ReactorBridge[F] =
    bridge(dispatcher, CancellationReporter.core[F])

  private def bridge[F[_]: Sync](dispatcher: Dispatcher[F], reporter: CancellationReporter[F]): ReactorBridge[F] = new:
    def toMono[A](fa: F[A]): Mono[A] =
      Mono.create: sink =>
        val (_, cancelToken) = dispatcher.unsafeToFutureCancelable(
          MonadCancel[F].guaranteeCase(fa):
            case Outcome.Succeeded(result) => result.map(sink.success)
            case Outcome.Errored(e)        => Sync[F].delay(sink.error(e))
            case Outcome.Canceled()        => Sync[F].delay(sink.success())
        )
        sink.onCancel(() =>
          cancelToken().failed.foreach(error => dispatcher.unsafeRunAndForget(reporter.failed(error)))(ExecutionContext.parasitic)
        ): Unit

  private trait CancellationReporter[F[_]]:
    def failed(error: Throwable): F[Unit]

  private object CancellationReporter:
    final case class Metrics[F[_]](cancellationFailure: F[Unit])

    def apply[F[_]: Monad: Meter](using StructuredLogger[F]): F[CancellationReporter[F]] =
      metered[F](core[F]).map(traced[F])

    def core[F[_]: Applicative]: CancellationReporter[F] = new:
      def failed(@unused error: Throwable): F[Unit] = Applicative[F].unit

    def metered[F[_]: Monad: Meter](delegate: CancellationReporter[F]): F[CancellationReporter[F]] =
      for
        counter <- Meter[F]
                     .counter[Long](ComponentMetrics.component("mcp_tool")("cancellation")("failure_count"))
                     .withDescription("Failed fiber cancellations while bridging an effect to Mono")
                     .create
        metrics  = Metrics[F](cancellationFailure = counter.inc())
      yield new:
        def failed(error: Throwable): F[Unit] = metrics.cancellationFailure *> delegate.failed(error)

    def traced[F[_]: Monad](delegate: CancellationReporter[F])(using StructuredLogger[F]): CancellationReporter[F] = new:
      def failed(error: Throwable): F[Unit] =
        StructuredLogger[F].error(error)(s"MCP: Error during fiber cancelation: ${error.getMessage}") *> delegate.failed(error)
