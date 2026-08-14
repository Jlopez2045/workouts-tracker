package dev.xrob0t.base.core.observability

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the user agrees to send diagnostics, and the reason the switch exists.
 *
 * This app ships no account and stores a training log that never leaves the
 * device. Crash reporting is the first thing that talks to a server, and that is
 * a change to what the app *is*, not just to how it is built — so it is
 * revocable, in the open, from Settings.
 *
 * Backed by `SharedPreferences` rather than DataStore on purpose. The value is
 * read exactly once, synchronously, on the first line of `Application.onCreate`
 * — before anything is injected and before any coroutine can be launched — and a
 * suspending read cannot answer that question in time.
 *
 * Deliberately *not* stored in the Room database: it must be readable before the
 * database opens, and it must survive a restore from a backup taken on a device
 * where the answer was different.
 */
class TelemetryConsent(private val prefs: SharedPreferences) {
    private val _isGranted = MutableStateFlow(prefs.getBoolean(KEY_GRANTED, DEFAULT_GRANTED))

    /** For the Settings switch, which has to reflect changes it did not make. */
    val isGranted: StateFlow<Boolean> = _isGranted.asStateFlow()

    /**
     * Revoking takes effect on the next launch, and the switch says so.
     *
     * Sentry cannot be un-started: its integrations install process-wide signal
     * and ANR handlers during `init`. Writing the flag and continuing is honest;
     * pretending the SDK stopped would not be.
     */
    fun set(granted: Boolean) {
        prefs.edit { putBoolean(KEY_GRANTED, granted) }
        _isGranted.value = granted
    }

    companion object {
        /**
         * Its own preferences file, so a future "clear settings" cannot silently
         * re-enable reporting by deleting the answer.
         */
        private const val FILE = "telemetry_consent"
        private const val KEY_GRANTED = "granted"

        /**
         * Defaults to on. The alternative — reporting nothing until the user
         * finds a switch — means the crashes worth fixing are exactly the ones
         * never sent, and this is a single-user app whose owner asked for it.
         * The Settings entry, not a default of `false`, is what makes it fair.
         */
        private const val DEFAULT_GRANTED = true

        fun from(context: Context): TelemetryConsent =
            TelemetryConsent(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
