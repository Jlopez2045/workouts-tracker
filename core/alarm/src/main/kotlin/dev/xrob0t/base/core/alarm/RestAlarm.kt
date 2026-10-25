package dev.xrob0t.base.core.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.model.RunningRest
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.observability.Telemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The alarm at the end of a rest: it rings until stopped, and shows on the lock
 * screen while the rest runs and while it rings.
 *
 * Scheduled with the system rather than timed by the screen, because the screen is
 * the one thing guaranteed not to be running — the phone is locked on a bench,
 * the app was swiped away, Android reclaimed the process. All three used to end a
 * rest in silence.
 *
 * Nothing here throws. A failure to schedule is reported at this edge, where the
 * system is called, and must not take the workout down with it.
 */
interface RestAlarm {
    /** Whether the alarm is sounding right now, for the Stop button in the app. */
    val isRinging: StateFlow<Boolean>

    /**
     * Rings when [rest] reaches its plan, and shows its clock until then. Replaces
     * any rest armed before.
     *
     * A rest already past its plan is left alone: its alarm has had its turn, and
     * arming it again would ring every time the workout is reopened.
     */
    fun arm(rest: RunningRest)

    /** The rest is over: no alarm to come, no card, no sound. */
    fun disarm()

    /** Stops the sound and leaves the rest running. */
    fun silence()
}

@Singleton
internal class AndroidRestAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val telemetry: Telemetry,
) : RestAlarm {
    private val alarms: AlarmManager? = context.getSystemService()
    private val notifications = RestNotifications(context)
    private val ringing = MutableStateFlow(false)

    /**
     * Guards [armed], [disarmed] and the switch of [ringing] to true. The workout
     * disarms from a background thread while the service rings on the main one,
     * and a rest logged in the instant its alarm fires must land on one side.
     */
    private val lock = Any()
    private var armed: SessionStepId? = null

    /**
     * The rest this process last disarmed, so an alarm that fired in the same
     * instant the rest was logged does not ring for a rest that is already over.
     */
    private var disarmed: SessionStepId? = null

    override val isRinging: StateFlow<Boolean> = ringing.asStateFlow()

    override fun arm(rest: RunningRest) {
        if (rest.endsAtUtcMillis <= clock.millis()) return

        synchronized(lock) {
            armed = rest.stepId
            disarmed = null
        }
        guarded(OPERATION_ARM) {
            schedule(rest)
            notifications.showRunning(rest)
        }
    }

    override fun disarm() {
        val wasRinging = synchronized(lock) {
            disarmed = armed
            armed = null
            ringing.value
        }
        guarded(OPERATION_DISARM) {
            RestAlarmService.armedRing(context)?.let { alarms?.cancel(it) }
            notifications.cancelRunning()
            if (wasRinging) RestAlarmService.stop(context)
        }
    }

    /**
     * Only a service that has reached the foreground is stopped: stopping one that
     * Android is still starting crashes the app. One still starting asks
     * [claimRing] once it is up, and stops itself if the rest is over.
     */
    override fun silence() {
        if (ringing.value) RestAlarmService.stop(context)
    }

    private inline fun guarded(operation: String, block: () -> Unit) {
        runCatching(block).onFailure { telemetry.reportFailure(operation, it) }
    }

    /**
     * Whether the service, now in the foreground, may ring for [rest]. Under one
     * lock with [disarm], so a disarm either sees the ring and stops it, or comes
     * first and is seen here — never neither, which rang for a rest already logged.
     */
    internal fun claimRing(rest: RunningRest): Boolean = synchronized(lock) {
        (disarmed != rest.stepId).also { if (it) ringing.value = true }
    }

    internal fun onSilenced() {
        ringing.value = false
    }

    /**
     * Exact, and allowed while the phone dozes: an inexact alarm can arrive minutes
     * late, which for a two-minute rest is no alarm at all. The inexact fallback is
     * only for Android 12, where the user can revoke exact alarms — late beats never.
     */
    private fun schedule(rest: RunningRest) {
        val manager = alarms ?: return
        val ring = RestAlarmService.ringIntent(context, rest)

        if (AlarmManagerCompat.canScheduleExactAlarms(manager)) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(manager, AlarmManager.RTC_WAKEUP, rest.endsAtUtcMillis, ring)
        } else {
            AlarmManagerCompat.setAndAllowWhileIdle(manager, AlarmManager.RTC_WAKEUP, rest.endsAtUtcMillis, ring)
        }
    }

    private companion object {
        const val OPERATION_ARM = "rest_alarm.arm"
        const val OPERATION_DISARM = "rest_alarm.disarm"
    }
}
