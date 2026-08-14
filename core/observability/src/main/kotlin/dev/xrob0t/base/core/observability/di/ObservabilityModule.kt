package dev.xrob0t.base.core.observability.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.observability.SentryTelemetry
import dev.xrob0t.base.core.observability.Telemetry
import dev.xrob0t.base.core.observability.TelemetryConsent
import javax.inject.Singleton

/**
 * Binds the one implementation.
 *
 * No test replacement is needed for this binding to be safe. Sentry is started
 * only from `MainApplication.onCreate`, which an instrumented test never runs —
 * it boots `HiltTestApplication` — so every static call [SentryTelemetry] makes
 * lands on an uninitialised SDK and returns without doing anything. Unit tests
 * have no Hilt graph at all and pass their own fake, as `DataGuardTest` does.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class ObservabilityModule {
    @Binds
    @Singleton
    internal abstract fun bindsTelemetry(impl: SentryTelemetry): Telemetry

    internal companion object {
        /**
         * A singleton because the flow behind it is what the Settings switch
         * observes — two instances would each hold their own, and toggling one
         * would leave the other showing the old answer.
         *
         * `Application.onCreate` builds its own instance before Hilt exists.
         * That is safe: both read the same preferences file, and the early one
         * is discarded after the single read it was made for.
         */
        @Provides
        @Singleton
        internal fun providesTelemetryConsent(@ApplicationContext context: Context): TelemetryConsent =
            TelemetryConsent.from(context)
    }
}
