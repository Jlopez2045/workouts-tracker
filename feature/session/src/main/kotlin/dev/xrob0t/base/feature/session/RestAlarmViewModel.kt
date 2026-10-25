package dev.xrob0t.base.feature.session

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.alarm.RestAlarm
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * The rest alarm as the rest card sees it: whether it is ringing, and a way to stop it.
 *
 * Its own ViewModel rather than more of [SessionViewModel], which logs sets: the
 * alarm is armed and disarmed by [RestAlarmSync], and all the screen does is offer
 * the Stop button while it rings.
 */
@HiltViewModel
class RestAlarmViewModel @Inject constructor(private val alarm: RestAlarm) : ViewModel() {
    val isRinging: StateFlow<Boolean> = alarm.isRinging

    fun onSilence() = alarm.silence()
}
