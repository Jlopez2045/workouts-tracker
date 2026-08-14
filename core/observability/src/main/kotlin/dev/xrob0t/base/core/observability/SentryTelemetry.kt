package dev.xrob0t.base.core.observability

import io.sentry.Breadcrumb
import io.sentry.ISpan
import io.sentry.Sentry
import io.sentry.SentryAttributes
import io.sentry.SentryLevel
import io.sentry.SentryLogLevel
import io.sentry.SpanStatus
import io.sentry.logger.SentryLogParameters
import io.sentry.metrics.SentryMetricsParameters
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [Telemetry] over the Sentry SDK.
 *
 * Every method is safe to call before — or without — `Sentry.init`: the SDK's
 * static facade degrades to a no-op when disabled, which is what makes the
 * consent switch and the DSN-less debug build work without a second code path.
 */
@Singleton
internal class SentryTelemetry @Inject constructor() : Telemetry {
    /**
     * Reported as an *error event*, not a message, so the stack trace is the
     * grouping key and the issue behaves like the crash it would have been.
     *
     * The fingerprint keeps `{{ default }}` in front of the operation rather
     * than replacing it: Sentry still splits by stack trace, and the operation
     * only prevents two unrelated failures that happen to share a frame from
     * merging into one unreadable issue.
     */
    override fun reportFailure(operation: String, cause: Throwable, context: Map<String, String>) {
        Sentry.captureException(cause) { scope ->
            scope.level = SentryLevel.ERROR
            scope.setTag(TAG_OPERATION, operation)
            scope.fingerprint = listOf("{{ default }}", operation)
            context.forEach { (key, value) -> scope.setContexts(key, value) }
        }
    }

    override fun breadcrumb(category: String, message: String, data: Map<String, String>) {
        Sentry.addBreadcrumb(
            Breadcrumb().apply {
                this.category = category
                this.message = message
                this.level = SentryLevel.INFO
                data.forEach { (key, value) -> setData(key, value) }
            },
        )
    }

    /**
     * A child of whatever transaction is already open, or its own transaction
     * when there is none.
     *
     * The fallback matters because most of what is worth timing here — the
     * catalogue seed, a backup import — runs off a coroutine on the application
     * scope, where no screen transaction is in flight to hang a child from.
     *
     * The span is deliberately not bound to the Sentry scope. Scope is
     * thread-local and these blocks suspend, so binding would leak this span
     * onto whatever unrelated work the dispatcher hands that thread next.
     *
     * The price, and it is worth stating because the result looks like a bug:
     * a standalone transaction gets **no children**. The Room queries running
     * inside the block are auto-instrumented against whatever is bound to the
     * scope — usually the Activity — so the seed shows as a flat 31ms rather
     * than a tree. Duration is honest; nesting is not. Binding safely needs
     * `sentry-kotlin-extensions` and its `SentryContext`, which is a dependency
     * this app does not otherwise need.
     */
    override suspend fun <T> span(operation: String, description: String?, block: suspend () -> T): T {
        val span: ISpan = Sentry.getSpan()?.startChild(operation, description)
            ?: Sentry.startTransaction(description ?: operation, operation)

        return try {
            block().also { span.status = SpanStatus.OK }
        } catch (@Suppress("TooGenericExceptionCaught") cause: Throwable) {
            // Genuinely everything: the span has to be closed as failed whatever
            // came out, and it is rethrown on the next line, so nothing is
            // swallowed by catching wide here.
            span.throwable = cause
            span.status = SpanStatus.INTERNAL_ERROR
            throw cause
        } finally {
            span.finish()
        }
    }

    override fun log(level: TelemetryLevel, message: String, attributes: Map<String, String>) = Sentry.logger().log(
        level.toSentry(),
        SentryLogParameters.create(SentryAttributes.fromMap(attributes)),
        // The message is passed as a literal format string with no
        // arguments. Anything interpolated into it would become part of the
        // log's identity, and a million distinct messages is not a log.
        message,
    )

    private fun TelemetryLevel.toSentry(): SentryLogLevel = when (this) {
        TelemetryLevel.DEBUG -> SentryLogLevel.DEBUG
        TelemetryLevel.INFO -> SentryLogLevel.INFO
        TelemetryLevel.WARN -> SentryLogLevel.WARN
        TelemetryLevel.ERROR -> SentryLogLevel.ERROR
    }

    override fun count(metric: String, tags: Map<String, String>) =
        Sentry.metrics().count(metric, 1.0, null, tags.asParameters())

    override fun distribution(metric: String, value: Double, unit: String?, tags: Map<String, String>) =
        Sentry.metrics().distribution(metric, value, unit, tags.asParameters())

    override fun setTag(key: String, value: String) = Sentry.setTag(key, value)

    /**
     * Metric tags are dimensions the series is split by, so they carry the same
     * low-cardinality rule as everything else here: one series per exercise id
     * is not a chart, it is a bill.
     */
    private fun Map<String, String>.asParameters(): SentryMetricsParameters =
        SentryMetricsParameters.create(SentryAttributes.fromMap(this))

    private companion object {
        const val TAG_OPERATION = "operation"
    }
}
