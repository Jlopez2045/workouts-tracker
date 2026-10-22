package dev.xrob0t.base.core.health

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * The daily energy target the intake panel is drawn against.
 *
 * The user's own number, typed in: Health Connect carries what was eaten, not
 * what was planned, and the plan lives in whichever nutrition app set it. Without
 * one the panel still shows intake; with one, a fortnight at 1,700 against 2,500
 * is visible at a glance, which is the case the context strip exists for.
 */
interface CalorieTarget {
    /** Null until set. */
    val kcal: StateFlow<Int?>

    /** Null clears it. A number outside [RANGE] is a typo, not a diet, and is refused. */
    fun set(value: Int?)

    companion object {
        val RANGE = 800..8_000
    }
}

/**
 * [CalorieTarget] in `SharedPreferences`, for the reason `TelemetryConsent` uses
 * them, and kept out of the training database so a restored backup cannot
 * silently change it.
 */
internal class PreferencesCalorieTarget @Inject constructor(@ApplicationContext context: Context) : CalorieTarget {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _kcal = MutableStateFlow(prefs.getInt(KEY, NONE).takeIf { it in CalorieTarget.RANGE })

    override val kcal: StateFlow<Int?> = _kcal.asStateFlow()

    override fun set(value: Int?) {
        require(value == null || value in CalorieTarget.RANGE) { "A daily target is ${CalorieTarget.RANGE} kcal." }
        prefs.edit { if (value == null) remove(KEY) else putInt(KEY, value) }
        _kcal.value = value
    }

    private companion object {
        const val FILE = "context_preferences"
        const val KEY = "calorie_target"
        const val NONE = 0
    }
}
