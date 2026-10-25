package dev.xrob0t.base

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dev.xrob0t.base.core.alarm.RestAlarm
import dev.xrob0t.base.core.model.RunningRest
import dev.xrob0t.base.core.model.SessionStepId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * The rest alarm end to end: the alarm manager fires, the service starts, the
 * sound loops, and the card is there to stop it.
 *
 * Here rather than in `:core:alarm` because every piece is real — the scheduled
 * alarm, the Hilt-injected service, the notification manager — and only the app
 * has all of them.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RestAlarmTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var alarm: RestAlarm

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        hiltRule.inject()
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        alarm.disarm()
        waitUntil { !alarm.isRinging.value }
    }

    @Test
    fun a_rest_shows_its_clock_then_rings_at_its_plan() {
        alarm.arm(restEndingIn(seconds = 3))
        assertTrue("the running rest shows on the lock screen", waitUntil { card(CHANNEL_RUNNING) != null })

        assertTrue("the alarm must ring at the plan", waitUntil { alarm.isRinging.value })

        assertTrue("a ringing alarm must have a card", waitUntil { card(CHANNEL_RINGING) != null })
        val ringing = card(CHANNEL_RINGING)
        assertEquals(Notification.VISIBILITY_PUBLIC, ringing?.visibility)
        assertEquals(Notification.CATEGORY_ALARM, ringing?.category)
        assertTrue("the clock gives way to the alarm", waitUntil { card(CHANNEL_RUNNING) == null })
    }

    /** It rings until stopped: a few seconds later, nobody has stopped it. */
    @Test
    fun a_ringing_alarm_keeps_ringing() {
        alarm.arm(restEndingIn(seconds = 1))
        waitUntil { alarm.isRinging.value }

        SystemClock.sleep(STILL_RINGING_AFTER_MILLIS)

        assertTrue("an alarm must ring until it is stopped", alarm.isRinging.value)
    }

    /** The card's Stop button, which is the only way to stop it with the phone locked. */
    @Test
    fun the_card_stops_the_alarm() {
        alarm.arm(restEndingIn(seconds = 1))
        waitUntil { alarm.isRinging.value }

        waitUntil { card(CHANNEL_RINGING) != null }
        val stop = card(CHANNEL_RINGING)?.actions?.singleOrNull()
        assertNotNull("the card must carry a Stop button", stop)
        stop?.actionIntent?.send()

        assertTrue("Stop must silence it", waitUntil { !alarm.isRinging.value })
        assertTrue("and take the card with it", waitUntil { card(CHANNEL_RINGING) == null })
    }

    @Test
    fun silencing_from_the_app_stops_the_alarm() {
        alarm.arm(restEndingIn(seconds = 1))
        waitUntil { alarm.isRinging.value }

        alarm.silence()

        assertTrue(waitUntil { !alarm.isRinging.value })
    }

    @Test
    fun a_rest_logged_before_its_plan_never_rings() {
        alarm.arm(restEndingIn(seconds = 2))
        alarm.disarm()

        assertFalse("a disarmed rest must stay quiet", waitUntil(timeoutMillis = 4_000) { alarm.isRinging.value })
        assertTrue("and leave no card behind", waitUntil { card(CHANNEL_RUNNING) == null })
    }

    /** Reopening a workout whose rest already rang must not ring it again. */
    @Test
    fun a_rest_already_past_its_plan_is_left_alone() {
        alarm.arm(restEndingIn(seconds = -5))

        assertFalse(waitUntil(timeoutMillis = 2_000) { alarm.isRinging.value })
        assertNull(card(CHANNEL_RUNNING))
    }

    private fun restEndingIn(seconds: Int): RunningRest {
        val planned = 60.seconds
        val startedAt = System.currentTimeMillis() - planned.inWholeMilliseconds + seconds * 1_000L
        return RunningRest(SessionStepId(nextStep++), startedAt, planned)
    }

    private fun card(channel: String): Notification? =
        notifications.activeNotifications.map { it.notification }.firstOrNull { it.channelId == channel }

    private fun waitUntil(timeoutMillis: Long = 10_000, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(POLL_MILLIS)
        return condition()
    }

    private companion object {
        // The channel ids `:core:alarm` posts on; internal there, so restated here.
        const val CHANNEL_RUNNING = "rest_clock"
        const val CHANNEL_RINGING = "rest_alarm"
        const val POLL_MILLIS = 100L
        const val STILL_RINGING_AFTER_MILLIS = 4_000L

        var nextStep = 1L
    }
}
