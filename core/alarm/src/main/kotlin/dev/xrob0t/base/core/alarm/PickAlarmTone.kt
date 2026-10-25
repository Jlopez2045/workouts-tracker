package dev.xrob0t.base.core.alarm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.IntentCompat

/**
 * The system's own sound picker, opened on the phone's alarm sounds.
 *
 * Rather than a list drawn here: it already previews each sound as it is tapped, at
 * the alarm volume the alarm will actually use, and lists the sounds the user has
 * added to the phone alongside the built-in ones.
 *
 * Answers null when the user backs out, which leaves the choice as it was.
 */
class PickAlarmTone : ActivityResultContract<AlarmTone, AlarmTone?>() {
    override fun createIntent(context: Context, input: AlarmTone): Intent =
        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            // A silent rest alarm is a rest timer that never says anything.
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, input.toUri())

    override fun parseResult(resultCode: Int, intent: Intent?): AlarmTone? = intent
        ?.takeIf { resultCode == Activity.RESULT_OK }
        ?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        ?.toAlarmTone()
}
