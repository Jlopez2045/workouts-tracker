package dev.xrob0t.base.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.alarm.AlarmTone
import dev.xrob0t.base.core.alarm.AlarmTones
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The rest alarm's sound, for the Settings row that changes it.
 *
 * Apart from [SettingsViewModel], which is about getting data in and out of the
 * phone; this is about how the phone behaves during a workout.
 */
@HiltViewModel
class AlarmToneViewModel @Inject constructor(private val tones: AlarmTones) : ViewModel() {
    val tone: StateFlow<AlarmTone> = tones.tone

    /** What the chosen sound is called, read again whenever the choice changes. */
    val title: StateFlow<String?> = tones.tone
        .map(tones::titleOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun onChosen(tone: AlarmTone) = tones.choose(tone)

    private companion object {
        /** Survives a rotation without re-reading the media store. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
