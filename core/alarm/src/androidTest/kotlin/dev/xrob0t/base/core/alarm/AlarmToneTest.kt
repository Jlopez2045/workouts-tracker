package dev.xrob0t.base.core.alarm

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** What the system picker hands back, and what survives a restart. */
@RunWith(AndroidJUnit4::class)
class AlarmToneTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val picker = PickAlarmTone()

    @After
    fun forget() = PreferencesAlarmTones(context, Dispatchers.IO).choose(AlarmTone.DeviceAlarm)

    /** "Default" comes back as the settings pointer, which must keep following the phone. */
    @Test
    fun picking_default_follows_the_phone_alarm() {
        val result = picker.parseResult(Activity.RESULT_OK, picked(Settings.System.DEFAULT_ALARM_ALERT_URI))

        assertEquals(AlarmTone.DeviceAlarm, result)
    }

    @Test
    fun picking_a_sound_keeps_that_sound() {
        val uri = Uri.parse("content://media/internal/audio/media/42")

        assertEquals(AlarmTone.Picked(uri.toString()), picker.parseResult(Activity.RESULT_OK, picked(uri)))
    }

    @Test
    fun backing_out_changes_nothing() {
        assertNull(picker.parseResult(Activity.RESULT_CANCELED, null))
    }

    @Test
    fun the_picker_opens_on_the_current_choice() {
        val current = AlarmTone.Picked("content://media/internal/audio/media/42")
        val intent = picker.createIntent(context, current)

        assertEquals(RingtoneManager.TYPE_ALARM, intent.getIntExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, -1))
        assertEquals(
            Uri.parse(current.uri),
            IntentCompat.getParcelableExtra(intent, RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri::class.java),
        )
    }

    @Test
    fun a_choice_survives_a_restart() {
        val chosen = AlarmTone.Picked("content://media/internal/audio/media/42")
        PreferencesAlarmTones(context, Dispatchers.IO).choose(chosen)

        assertEquals(chosen, PreferencesAlarmTones(context, Dispatchers.IO).tone.value)
    }

    @Test
    fun the_phone_alarm_has_a_name() = runBlocking {
        assertNotNull(PreferencesAlarmTones(context, Dispatchers.IO).titleOf(AlarmTone.DeviceAlarm))
    }

    private fun picked(uri: Uri) = Intent().putExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, uri)
}
