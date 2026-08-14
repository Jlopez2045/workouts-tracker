package dev.xrob0t.base.core.observability

/**
 * Severity for [Telemetry.log].
 *
 * Its own type rather than the vendor's, so `:core:data` can choose a level
 * without importing `io.sentry`. Deliberately four values, not six: this app has
 * no use for a level below DEBUG, and FATAL is what [Telemetry.reportFailure]
 * is for.
 */
enum class TelemetryLevel { DEBUG, INFO, WARN, ERROR }

/**
 * Everything the app is allowed to say about itself at runtime.
 *
 * An interface rather than static `Sentry.` calls throughout, for two reasons
 * that both bite in practice. A unit test can assert *that a failure was
 * reported* — which is the only way the reporting itself stays correct, since a
 * telemetry call that silently stopped firing looks exactly like a period with
 * no bugs. And the vendor stays in one module: `:core:observability` is the only
 * place that names `io.sentry`, so the data and feature layers depend on this
 * file and not on a SaaS.
 *
 * Deliberately small. Each verb maps onto something Sentry already models well —
 * an issue, a trail, a span, a log line, a counter, a distribution, a tag — and
 * nothing here is a general-purpose logging framework in disguise.
 */
interface Telemetry {
    /**
     * A failure the user did not see, and the reason this interface exists.
     *
     * Every repository here catches `Throwable` and returns
     * `DataError.Unexpected`, so the crash handler never sees it: the screen
     * shows "something went wrong" and the stack trace dies on the device. That
     * is the class of bug that survives longest, because nothing outside the
     * user's memory records it.
     *
     * @param operation a stable, low-cardinality name (`session.start`,
     *   `backup.import`). It becomes the issue's fingerprint, so it must not
     *   carry ids or user text — otherwise every occurrence is its own issue and
     *   the grouping is worthless.
     */
    fun reportFailure(operation: String, cause: Throwable, context: Map<String, String> = emptyMap())

    /**
     * A thing that happened, kept only to explain a later failure.
     *
     * Breadcrumbs cost nothing until an event is sent, at which point the last
     * hundred are attached to it. "Started session, logged four sets, opened the
     * progression banner, crashed" is a bug report; a bare stack trace is not.
     */
    fun breadcrumb(category: String, message: String, data: Map<String, String> = emptyMap())

    /**
     * Times a block and records it as a span on the active transaction.
     *
     * The result of [block] is returned untouched and exceptions propagate, so
     * wrapping a call is never a behaviour change — the span is marked failed on
     * the way out. Reserved for work with a plausible reason to be slow: a
     * database migration, an import, the catalogue seed.
     */
    suspend fun <T> span(operation: String, description: String? = null, block: suspend () -> T): T

    /**
     * A structured log line, searchable on its own without an event to hang off.
     *
     * The distinction from the other three verbs is what makes this worth
     * having. A breadcrumb is discarded unless something later fails, so it
     * cannot answer "has this ever happened". An error event creates an issue,
     * which is a claim that someone should go and fix it. A log is the middle:
     * a permanent, queryable record of something that went wrong and is
     * *allowed* to go wrong — a name collision the user was told about, a link
     * that would not preview.
     */
    fun log(level: TelemetryLevel, message: String, attributes: Map<String, String> = emptyMap())

    /**
     * Adds one to a named counter — "this happened again".
     *
     * The difference from a breadcrumb is that a breadcrumb only exists if
     * something later fails, while a counter is a series in its own right. "How
     * many workouts were started this month" is not a question breadcrumbs can
     * answer at all.
     */
    fun count(metric: String, tags: Map<String, String> = emptyMap())

    /**
     * Records one observation of a value that varies, for the percentiles.
     *
     * A mean hides the case worth knowing about. Export size and step count are
     * both distributions whose tail is the interesting part: the 99th percentile
     * export is the one that will eventually run out of memory.
     */
    fun distribution(metric: String, value: Double, unit: String? = null, tags: Map<String, String> = emptyMap())

    /**
     * Long-lived, searchable context attached to every subsequent event.
     *
     * For facts that shape a whole run and would otherwise have to be guessed
     * from the stack trace — whether a workout was in progress, how large the
     * training history is. Indexed by Sentry, so the same low-cardinality rule
     * as `operation` applies: a tag per user id makes the index useless.
     */
    fun setTag(key: String, value: String)
}
