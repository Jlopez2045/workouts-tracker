package dev.xrob0t.base.core.alarm

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.xrob0t.base.core.model.RunningRest

/**
 * The two cards a rest shows: the clock while it runs, and the alarm once it is over.
 *
 * Both are public on the lock screen. A rest timer is the one thing in this app
 * that is used with the phone locked in a pocket, and a card that only says
 * "content hidden" is no use with chalk on your hands.
 *
 * Both count **up** from the moment the set was logged, like the clock in the app:
 * the plan is a target beside it, and once it passes the overshoot stays visible.
 */
internal class RestNotifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun showRunning(rest: RunningRest) {
        val notification = base(CHANNEL_RUNNING, rest, R.string.alarm_running_title)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOnlyAlertOnce(true)
            .build()

        post(RUNNING_ID, notification)
    }

    fun cancelRunning() = manager.cancel(RUNNING_ID)

    /**
     * The alarm card, posted by the service as its foreground notification.
     *
     * Swiping it away stops the alarm too: Android 14+ lets the user dismiss a
     * service's card, and a sound left playing with no Stop button anywhere is the
     * worst outcome this file can produce.
     */
    fun ringing(rest: RunningRest, stop: PendingIntent): Notification =
        base(CHANNEL_RINGING, rest, R.string.alarm_ringing_title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            // Lights the screen on a locked phone, as an alarm clock does. On an
            // unlocked one Android shows a heads-up card instead.
            .setFullScreenIntent(openApp(), true)
            .addAction(0, context.getString(R.string.alarm_stop), stop)
            .setDeleteIntent(stop)
            // Shown expanded on Android 16+, so Stop is one tap on the lock screen
            // rather than an expand and then a tap.
            .setRequestPromotedOngoing(true)
            // Android 12+ otherwise holds a service's card back for up to ten seconds.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun base(channel: String, rest: RunningRest, titleRes: Int): NotificationCompat.Builder {
        ensureChannels()

        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_rest_timer)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(R.string.alarm_planned, rest.plannedClock()))
            .setWhen(rest.startedAtUtcMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            // A live chip in the status bar on Android 16+, counting; ignored before.
            .setRequestPromotedOngoing(true)
    }

    /** Back to the workout, as the launcher icon would: the task comes forward as it was. */
    private fun openApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }

    private fun post(id: Int, notification: Notification) {
        val denied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (!denied) manager.notify(id, notification)
    }

    /**
     * Neither channel makes a sound of its own. The alarm's sound is played by the
     * service, on the alarm stream and on a loop; a channel sound would be a second,
     * shorter one on the notification stream that the ringer switch can silence.
     *
     * The clock's channel is default importance, not low, although it never makes a
     * sound: Android hides low-importance cards from the lock screen, which is the
     * one place this card is for.
     */
    private fun ensureChannels() = manager.createNotificationChannelsCompat(
        listOf(
            channel(CHANNEL_RUNNING, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.alarm_channel_running)
                .setDescription(context.getString(R.string.alarm_channel_running_description))
                .build(),
            channel(CHANNEL_RINGING, NotificationManagerCompat.IMPORTANCE_HIGH, R.string.alarm_channel_ringing)
                .setDescription(context.getString(R.string.alarm_channel_ringing_description))
                .build(),
        ),
    )

    private fun channel(id: String, importance: Int, nameRes: Int) = NotificationChannelCompat.Builder(id, importance)
        .setName(context.getString(nameRes))
        .setSound(null, null)
        .setVibrationEnabled(false)
        .setShowBadge(false)

    companion object {
        private const val CHANNEL_RUNNING = "rest_clock"
        internal const val CHANNEL_RINGING = "rest_alarm"
        private const val RUNNING_ID = 1
        internal const val RINGING_ID = 2
    }
}

/**
 * Whether the alarm's card is turned off, so it rings with nothing to stop it from
 * outside the app — notifications denied, or the alarm channel switched off.
 */
fun Context.isRestCardBlocked(): Boolean {
    val manager = NotificationManagerCompat.from(this)
    val channel = manager.getNotificationChannelCompat(RestNotifications.CHANNEL_RINGING)

    return !manager.areNotificationsEnabled() || channel?.importance == NotificationManagerCompat.IMPORTANCE_NONE
}

/** Where the user turns the card back on: this app's page in the system notification settings. */
fun Context.restCardSettingsIntent(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

/** In the chronometer's own format, so the plan and the clock beside it read alike. */
private fun RunningRest.plannedClock(): String = DateUtils.formatElapsedTime(planned.inWholeSeconds)
