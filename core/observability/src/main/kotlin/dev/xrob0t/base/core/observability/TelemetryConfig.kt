package dev.xrob0t.base.core.observability

/**
 * Everything the telemetry backend needs to know about *this* build and *this*
 * user's wishes, passed in rather than read from a `BuildConfig` here.
 *
 * `:core:observability` has no build config of its own and no opinion about
 * which app it is embedded in, which is what keeps it a library and keeps its
 * behaviour testable: a test constructs the config it wants to check.
 *
 * @param dsn where events go. Empty disables the SDK outright — that is the
 *   supported way to build a variant that reports nothing.
 * @param environment the Sentry environment, e.g. `debug` or `production`. It is
 *   the axis every dashboard and alert filters on, so a debug run must never be
 *   able to page someone about production.
 * @param debuggable whether this is a debuggable build. Turns on the SDK's own
 *   logging and, deliberately, ANR reporting while a debugger is attached —
 *   both of which would be noise in a shipped app.
 * @param consented whether the user has agreed to send diagnostics. False means
 *   the SDK is never started at all: see [SentryInitializer].
 * @param tracesSampleRate fraction of transactions recorded, 0.0–1.0.
 * @param sessionReplaySampleRate fraction of *whole sessions* recorded as
 *   replays. Distinct from the on-error rate, which is always 1.0 — a replay of
 *   the thirty seconds before a crash is the point, a replay of every workout is
 *   a surveillance tape.
 */
data class TelemetryConfig(
    val dsn: String,
    val environment: String,
    val debuggable: Boolean,
    val consented: Boolean,
    val tracesSampleRate: Double = 1.0,
    val sessionReplaySampleRate: Double = 0.0,
) {
    init {
        require(tracesSampleRate in 0.0..1.0) { "tracesSampleRate must be in 0.0..1.0, was $tracesSampleRate" }
        require(sessionReplaySampleRate in 0.0..1.0) {
            "sessionReplaySampleRate must be in 0.0..1.0, was $sessionReplaySampleRate"
        }
        require(environment.isNotBlank()) { "environment must not be blank" }
    }

    /** Starting the SDK with no DSN is a no-op that still costs a thread and a disk cache. */
    val isEnabled: Boolean get() = consented && dsn.isNotBlank()
}
