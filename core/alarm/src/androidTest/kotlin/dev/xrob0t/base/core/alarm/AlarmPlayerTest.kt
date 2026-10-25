package dev.xrob0t.base.core.alarm

import android.media.RingtoneManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The sound itself, against a real audio stack.
 *
 * Instrumented because every interesting failure lives outside the code: which
 * tones the phone has, whether the URI it hands back can be opened, and whether
 * `MediaPlayer` keeps going past the end of a short file.
 */
@RunWith(AndroidJUnit4::class)
class AlarmPlayerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val player = AlarmPlayer(context)

    @After
    fun stop() = player.stop()

    @Test
    fun the_phone_alarm_sounds() {
        player.start(AlarmTone.DeviceAlarm)

        assertTrue("the rest alarm must be audible", player.isSounding)
    }

    /**
     * The whole point of the change: the old cue was a notification tone played
     * once, and over in a second. A notification tone is the shortest sound the
     * phone has, so if it is still going after three seconds, it is looping.
     */
    @Test
    fun a_short_tone_keeps_sounding_until_stopped() {
        val short = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
        assertNotNull("the emulator image ships a notification tone", short)

        player.start(AlarmTone.Picked(short.toString()))
        SystemClock.sleep(LONGER_THAN_A_NOTIFICATION_MILLIS)

        assertTrue("an alarm must loop, not play once", player.isSounding)
    }

    @Test
    fun stopping_silences_it() {
        player.start(AlarmTone.DeviceAlarm)
        player.stop()

        assertFalse(player.isSounding)
    }

    /** A picked sound can be deleted afterwards; the rest must still end audibly. */
    @Test
    fun a_tone_that_cannot_be_opened_falls_back_to_the_phone_alarm() {
        player.start(AlarmTone.Picked("content://media/internal/audio/media/987654321"))

        assertTrue("a missing tone must not leave the rest silent", player.isSounding)
    }

    private companion object {
        const val LONGER_THAN_A_NOTIFICATION_MILLIS = 3_000L
    }
}
