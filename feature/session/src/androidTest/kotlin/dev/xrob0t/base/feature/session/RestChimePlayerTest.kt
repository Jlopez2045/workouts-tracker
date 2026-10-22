package dev.xrob0t.base.feature.session

import android.media.RingtoneManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The cue itself, tested against a real audio stack.
 *
 * Instrumented because every interesting failure lives outside the code: which
 * tones the device has set, whether the URI it hands back can actually be
 * opened, and whether `MediaPlayer` reaches the point of making a noise.
 */
@RunWith(AndroidJUnit4::class)
class RestChimePlayerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun sounds_a_cue_on_a_device_that_has_tones() {
        val player = RestChimePlayer(context)

        try {
            player.play()
            assertTrue("the rest cue must be audible", player.isSounding)
        } finally {
            player.release()
        }
    }

    @Test
    fun a_repeated_cue_restarts_rather_than_being_dropped() {
        val player = RestChimePlayer(context)

        try {
            player.play()
            player.play()
            assertTrue("a cue arriving mid-playback must restart", player.isSounding)
        } finally {
            player.release()
        }
    }

    /**
     * Guards the bug this file was written for: `getDefaultUri` answers with a
     * constant pointer for every type, so a fallback chain built on it can never
     * advance past the first entry. A device with no notification tone was left
     * permanently silent.
     */
    @Test
    fun the_alarm_tone_is_a_usable_fallback_when_notifications_are_silent() {
        val viaDefault = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        assertNotNull("getDefaultUri is never null, so it cannot drive a fallback", viaDefault)

        val alarm = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
        assertNotNull("the fallback the cue relies on must resolve to a real tone", alarm)
    }
}
