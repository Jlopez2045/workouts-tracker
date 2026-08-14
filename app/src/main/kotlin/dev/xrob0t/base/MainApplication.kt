package dev.xrob0t.base

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.xrob0t.base.core.data.di.ApplicationScope
import dev.xrob0t.base.core.data.seed.CatalogueSeeder
import dev.xrob0t.base.core.observability.SentryInitializer
import dev.xrob0t.base.core.observability.Telemetry
import dev.xrob0t.base.core.observability.TelemetryConfig
import dev.xrob0t.base.core.observability.TelemetryConsent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point.
 *
 * `@HiltAndroidApp` is what triggers Dagger's code generation for the whole
 * dependency graph — it must sit on the Application class and nowhere else.
 *
 * The only work here is starting telemetry and seeding the exercise catalogue.
 * The seed is launched on the application scope rather than awaited: it touches
 * the database off the main thread and no frame waits for it. Everything else
 * belongs in an `androidx.startup.Initializer` or lazy injection, because work
 * in `onCreate` delays cold start directly.
 */
@HiltAndroidApp
class MainApplication : Application() {
    @Inject
    lateinit var seeder: CatalogueSeeder

    @Inject
    lateinit var telemetry: Telemetry

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        // Before super.onCreate, which is where Hilt builds the object graph.
        // A missing binding or a throwing @Provides crashes there, and that is
        // precisely the crash worth having a report of — start the SDK after it
        // and the report is of a process that never got far enough to send one.
        //
        // Consent is read straight from preferences for the same reason: nothing
        // is injectable yet.
        startTelemetry()

        super.onCreate()

        scope.launch {
            telemetry.span(SPAN_SEED, "Seed exercise catalogue") { seeder.seedIfEmpty() }
        }
    }

    private fun startTelemetry() {
        SentryInitializer.init(
            context = this,
            config = TelemetryConfig(
                dsn = BuildConfig.SENTRY_DSN,
                // The axis every alert and dashboard filters on. Without it a
                // crash on this developer's desk is indistinguishable from one
                // on a real device.
                environment = if (BuildConfig.DEBUG) ENV_DEBUG else ENV_PRODUCTION,
                debuggable = BuildConfig.DEBUG,
                consented = TelemetryConsent.from(this).isGranted.value,
                // Everything, at this scale. One user generates a handful of
                // transactions per workout; sampling would trade the only copy
                // of a rare event for quota nobody is close to using.
                tracesSampleRate = 1.0,
                // Replays only when something breaks. See TelemetryConfig.
                sessionReplaySampleRate = 0.0,
            ),
        )
    }

    private companion object {
        const val ENV_DEBUG = "debug"
        const val ENV_PRODUCTION = "production"
        const val SPAN_SEED = "app.seed"
    }
}
