package dev.xrob0t.base.core.observability

import android.content.Context
import io.sentry.ProfileLifecycle
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid
import io.sentry.android.core.SentryAndroidOptions

/**
 * Starts the SDK, and is the whole of the app's observability policy.
 *
 * Called by hand from `MainApplication` rather than by the manifest's auto-init
 * provider. Auto-init runs earlier — before `Application.onCreate` — which is
 * genuinely better for catching startup crashes, but it can only read literal
 * values out of the manifest. Everything below that takes a lambda (the scrubber
 * on the way out, sampling that depends on the build) is unreachable from there,
 * and shipping a redaction policy is worth more than the few milliseconds.
 *
 * `SentryPerformanceProvider` is deliberately left in the manifest: it is a
 * separate provider that timestamps process start, and it is what makes the cold
 * start measurement honest no matter when `init` runs.
 *
 * **Every assignment below either differs from the SDK default or guards
 * privacy.** That rule is what keeps this file readable: a line here is a
 * decision, not a restatement.
 *
 * Already on by default and therefore absent: ANR detection, NDK crash capture,
 * activity-load tracing, activity and user-interaction *breadcrumbs*, release
 * health (`enableAutoSessionTracking`, 30s background timeout), scope
 * persistence across process death, stack traces on messages, metrics, and
 * unsampled errors (`sampleRate` null, meaning send everything).
 *
 * Defaults were read off a constructed `SentryAndroidOptions` for SDK 8.53.0,
 * not from the docs — and the two disagree. `attachServerName` is `true` on
 * `SentryOptions` and `false` once Android overrides it, which is exactly the
 * kind of difference that makes "it's the default anyway" the wrong reason to
 * delete a line. Re-read them when bumping the SDK.
 */
object SentryInitializer {
    /**
     * @return true if the SDK was started. False means the user has not
     *   consented or the build carries no DSN — in both cases nothing is
     *   started, no cache directory is created and no thread is spawned, which
     *   is a stronger guarantee than an SDK that is running but muted.
     */
    fun init(context: Context, config: TelemetryConfig): Boolean {
        if (!config.isEnabled) return false

        SentryAndroid.init(context) { options ->
            options.configureCore(config)
            options.configureErrorDetail()
            options.configureTracing(config)
            options.configureResilience()
            options.configureReplay(config)
            options.configureDataPolicy()
        }
        return true
    }
}

private fun SentryAndroidOptions.configureCore(config: TelemetryConfig) {
    dsn = config.dsn
    environment = config.environment
    isDebug = config.debuggable
    setDiagnosticLevel(SentryLevel.INFO)

    // release and dist are left to the SDK, which derives them from the package
    // manager as `id@versionName+versionCode`. That is the same string the
    // Gradle plugin stamps onto the uploaded ProGuard mapping, and if the two
    // ever disagree every release stack trace arrives unminified.

    // Structured logs. Off by default, and the one switch that turns
    // Telemetry.log from a no-op into a searchable stream.
    logs.isEnabled = true
}

/**
 * The attachments that turn "it crashed" into "I can see what you saw".
 *
 * Screenshot and view hierarchy are both off by default in the SDK and are the
 * single biggest upgrade to an Android crash report: a Compose stack trace names
 * recomposition scopes, not screens, so without a picture the first question is
 * always "where were you".
 */
private fun SentryAndroidOptions.configureErrorDetail() {
    isAttachScreenshot = true
    isAttachViewHierarchy = true

    // Every thread's state, not just the one that threw. Deadlocks and "the UI
    // froze" reports are unreadable without it.
    isAttachThreads = true

    // 100 is the default and it is short: user-interaction and navigation
    // breadcrumbs alone can fill it during a long workout, evicting the ones
    // that explain the failure.
    maxBreadcrumbs = MAX_BREADCRUMBS

    // ANR detection is on by default; these two are not. A hang that killed the
    // process is reported on the next launch, with the thread dump that shows
    // what was blocking rather than the bare fact that something was.
    isReportHistoricalAnrs = true
    isAttachAnrThreadDump = true
}

private fun SentryAndroidOptions.configureTracing(config: TelemetryConfig) {
    tracesSampleRate = config.tracesSampleRate

    // Activity load tracing is already on; time-to-full-display is not. It is
    // the one that notices a list which paints instantly and then sits empty
    // waiting on the database — the failure mode this app actually has.
    isEnableTimeToFullDisplayTracing = true

    // Taps and scrolls as spans. Off by default, and the source of the
    // `screen:element` transactions that show which control was being used.
    isEnableUserInteractionTracing = true

    // UI profiling: sampled stack traces for the lifetime of each transaction,
    // which is what turns "this screen is slow" into a line number. TRACE ties
    // the profiler to transactions so it is never running with nothing to
    // attribute the samples to.
    profileSessionSampleRate = config.tracesSampleRate
    profileLifecycle = ProfileLifecycle.TRACE
    isStartProfilerOnAppStart = true

    // Profile the main thread during a hang, so an ANR arrives with the stack
    // that was actually blocking rather than a single sample of it.
    anrProfilingSampleRate = config.tracesSampleRate
}

/**
 * This app is used in gyms, which means basements, which means no signal.
 *
 * The defaults assume a connected device and drop envelopes once 30 are queued —
 * about one bad workout. Everything here exists so a crash in a basement is
 * still reported from the car park.
 */
private fun SentryAndroidOptions.configureResilience() {
    maxCacheItems = MAX_CACHED_ENVELOPES
    shutdownTimeoutMillis = SHUTDOWN_TIMEOUT_MS
}

/**
 * Video of the seconds before a crash, masked to the point of being safe.
 *
 * Session sampling defaults to zero — continuous recording of a user's workouts
 * is not diagnostics. On-error is 1.0, because a replay is only worth its
 * privacy cost when something actually went wrong.
 */
private fun SentryAndroidOptions.configureReplay(config: TelemetryConfig) {
    sessionReplay.onErrorSampleRate = 1.0
    sessionReplay.sessionSampleRate = config.sessionReplaySampleRate

    // The SDK's defaults, restated rather than assumed. These decide whether a
    // user's training notes leave the device, and a silent upstream default
    // change is not an acceptable way to find out.
    sessionReplay.setMaskAllText(true)
    sessionReplay.setMaskAllImages(true)
}

/**
 * Deliberately maximal, on the owner's explicit instruction.
 *
 * `sendDefaultPii` is Sentry's master switch for identifying data: the request
 * IP, the device name, and a generated installation id that turns "12 events"
 * into "12 events, 1 user affected" and makes release health count people rather
 * than processes. This app has one user, who asked for it.
 *
 * What is still redacted, and why it is not a contradiction: [TelemetryScrubber]
 * cuts the query string off URLs. That is not about identifying the user — it is
 * that a pasted share link can carry someone else's access token, and forwarding
 * a third party's credential to a SaaS is a security bug rather than a privacy
 * preference. Delete `beforeBreadcrumb` below to send those too.
 */
private fun SentryAndroidOptions.configureDataPolicy() {
    isSendDefaultPii = true

    // `sendDefaultPii` alone does not bring the device name: the Android options
    // override the Java default and turn this off, on the reasoning that a
    // hostname says little on a phone. Here there is one device and knowing
    // which one it was is worth having.
    isAttachServerName = true

    // Root detection reads the filesystem for a signal that is meaningless for a
    // local-only training log.
    isEnableRootCheck = false

    beforeBreadcrumb = SentryOptions.BeforeBreadcrumbCallback(TelemetryScrubber::scrubBreadcrumb)
}

private const val MAX_BREADCRUMBS = 200
private const val MAX_CACHED_ENVELOPES = 100
private const val SHUTDOWN_TIMEOUT_MS = 3_000L
