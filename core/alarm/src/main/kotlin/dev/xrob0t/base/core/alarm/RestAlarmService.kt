package dev.xrob0t.base.core.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.xrob0t.base.core.model.RunningRest
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.observability.Telemetry
import java.time.Clock
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Keeps a rest alarm sounding until it is stopped.
 *
 * A service because the alarm fires with the app in any state, killed included,
 * and a sound needs a process that Android will not reclaim halfway through it. It
 * runs only while ringing: the wait before is the alarm manager's.
 */
@AndroidEntryPoint(Service::class)
internal class RestAlarmService : Hilt_RestAlarmService() {
    @Inject
    lateinit var alarm: AndroidRestAlarm

    @Inject
    lateinit var tones: AlarmTones

    @Inject
    lateinit var telemetry: Telemetry

    @Inject
    lateinit var clock: Clock

    private val player by lazy { AlarmPlayer(this) }
    private val notifications by lazy { RestNotifications(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RING) ring(intent.toRunningRest() ?: unreadableRest()) else stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        player.stop()
        alarm.onSilenced()
        super.onDestroy()
    }

    /**
     * Into the foreground first, whatever happens next: Android started this
     * service on the promise that it would, and stopping before keeping it is a
     * crash.
     */
    private fun ring(rest: RunningRest) {
        val inForeground = runCatching {
            ServiceCompat.startForeground(
                this,
                RestNotifications.RINGING_ID,
                notifications.ringing(rest, stopAction()),
                foregroundType(),
            )
        }.onFailure { telemetry.reportFailure(OPERATION_RING, it) }.isSuccess

        if (!inForeground || !alarm.claimRing(rest)) {
            stopSelf()
            return
        }

        notifications.cancelRunning()
        player.start(tones.tone.value)
        // Still buzzing and still carded, but the one failure a user cannot report.
        if (!player.isSounding) telemetry.reportFailure(OPERATION_RING, IllegalStateException("No alarm tone played."))
    }

    /** Still rings: a card with the wrong clock beats a rest that ends in silence. */
    private fun unreadableRest(): RunningRest {
        telemetry.reportFailure(OPERATION_RING, IllegalStateException("Rest alarm fired without its rest."))
        return RunningRest(SessionStepId.NONE, clock.millis(), Duration.ZERO)
    }

    private fun stopAction(): PendingIntent = PendingIntent.getService(
        this,
        REQUEST_STOP,
        Intent(this, RestAlarmService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun foregroundType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
    } else {
        NO_TYPE
    }

    internal companion object {
        private const val ACTION_RING = "dev.xrob0t.base.core.alarm.action.RING"
        private const val ACTION_STOP = "dev.xrob0t.base.core.alarm.action.STOP"
        private const val EXTRA_STEP = "step"
        private const val EXTRA_STARTED_AT = "startedAtUtcMillis"
        private const val EXTRA_PLANNED = "plannedMillis"
        private const val MISSING = -1L
        private const val REQUEST_RING = 1
        private const val REQUEST_STOP = 2
        private const val NO_TYPE = 0
        private const val OPERATION_RING = "rest_alarm.ring"

        /**
         * What the alarm manager fires to ring for [rest]. Extras are not part of a
         * pending intent's identity, so arming a new rest replaces the old one
         * rather than adding a second.
         */
        fun ringIntent(context: Context, rest: RunningRest): PendingIntent = PendingIntent.getForegroundService(
            context,
            REQUEST_RING,
            ringAction(context)
                .putExtra(EXTRA_STEP, rest.stepId.value)
                .putExtra(EXTRA_STARTED_AT, rest.startedAtUtcMillis)
                .putExtra(EXTRA_PLANNED, rest.planned.inWholeMilliseconds),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** The armed alarm, or null when there is none to cancel. */
        fun armedRing(context: Context): PendingIntent? = PendingIntent.getForegroundService(
            context,
            REQUEST_RING,
            ringAction(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        )

        fun stop(context: Context) {
            context.stopService(Intent(context, RestAlarmService::class.java))
        }

        private fun ringAction(context: Context) = Intent(context, RestAlarmService::class.java).setAction(ACTION_RING)

        private fun Intent.toRunningRest(): RunningRest? {
            val (step, startedAt, planned) = listOf(EXTRA_STEP, EXTRA_STARTED_AT, EXTRA_PLANNED)
                .map { getLongExtra(it, MISSING) }
                .takeUnless { MISSING in it }
                ?: return null

            return runCatching { RunningRest(SessionStepId(step), startedAt, planned.milliseconds) }.getOrNull()
        }
    }
}
