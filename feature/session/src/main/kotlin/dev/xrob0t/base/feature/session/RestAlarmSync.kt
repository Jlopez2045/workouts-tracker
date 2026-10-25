package dev.xrob0t.base.feature.session

import dev.xrob0t.base.core.alarm.RestAlarm
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.RunningRest
import dev.xrob0t.base.core.model.runningRest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.transform
import javax.inject.Inject

/**
 * Keeps the rest alarm in step with the workout in progress, whatever screen is
 * open, or none.
 *
 * Follows the data rather than the session screen. A screen is not there when the
 * workout ends from elsewhere, when Android has reclaimed it, or for the instant
 * between finishing and navigating away — and each of those left an alarm armed
 * for a rest that no longer existed.
 */
class RestAlarmSync @Inject constructor(private val sessions: SessionRepository, private val alarm: RestAlarm) {
    /** Runs for as long as the process does. */
    suspend fun run() {
        sessions.observeActive()
            // A failed read says nothing about the rest, so it must not cancel its alarm;
            // no session at all is a real answer, and does.
            .transform { if (it is DataResult.Success) emit(it.data?.runningRest) }
            .distinctUntilChanged()
            .runningFold(Transition(previous = null, next = null)) { last, next -> Transition(last.next, next) }
            .collect(::follow)
    }

    /**
     * Arms the rest the workout moved into, or disarms the one it left — never
     * neither-to-neither, so starting the app outside a workout touches nothing.
     */
    private fun follow(transition: Transition) = when {
        transition.next != null -> alarm.arm(transition.next)
        transition.previous != null -> alarm.disarm()
        else -> Unit
    }

    private data class Transition(val previous: RunningRest?, val next: RunningRest?)
}
