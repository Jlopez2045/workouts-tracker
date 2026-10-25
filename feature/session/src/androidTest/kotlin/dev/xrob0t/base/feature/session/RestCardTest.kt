package dev.xrob0t.base.feature.session

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/**
 * The rest card's half of the alarm: a Stop button while it rings, and none
 * otherwise. Ringing itself is the alarm's job and is tested in `:app`, where the
 * service runs for real.
 */
@RunWith(AndroidJUnit4::class)
class RestCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun a_ringing_alarm_can_be_stopped_from_the_card() {
        val stops = mount(isAlarmRinging = true)

        compose.onNodeWithTag("session:stopAlarm").assertIsDisplayed().performClick()

        assertEquals("one tap, one stop", 1, stops.get())
    }

    @Test
    fun a_quiet_rest_offers_no_stop_button() {
        mount(isAlarmRinging = false)

        compose.onNodeWithTag("session:stopAlarm").assertDoesNotExist()
    }

    private fun mount(isAlarmRinging: Boolean): AtomicInteger = AtomicInteger().also { stops ->
        compose.setContent {
            MaterialTheme {
                RestCard(
                    step = REST,
                    startedAtUtcMillis = System.currentTimeMillis(),
                    isAlarmRinging = isAlarmRinging,
                    actions = actions(onSilenceAlarm = { stops.incrementAndGet() }),
                )
            }
        }
    }

    private companion object {
        val REST: SessionStep.Rest = SessionStep.Rest.fromStorage(
            id = SessionStepId(1L),
            position = 1,
            blockIndex = 0,
            round = 1,
            planned = 90.seconds,
            actualSeconds = null,
            isSkipped = false,
        )

        fun actions(onSilenceAlarm: () -> Unit) = SessionActions(
            onLog = {},
            onDraft = {},
            onSkip = {},
            onKeepPreviousWeight = {},
            onRestDone = {},
            onSelectStep = {},
            onEditStep = {},
            onDismissEdit = {},
            onEditDraft = {},
            onSaveEdit = {},
            onClearEdit = {},
            onOpenSwap = {},
            onSwap = {},
            onFinish = {},
            onDiscard = {},
            onSilenceAlarm = onSilenceAlarm,
            onBack = {},
        )
    }
}
