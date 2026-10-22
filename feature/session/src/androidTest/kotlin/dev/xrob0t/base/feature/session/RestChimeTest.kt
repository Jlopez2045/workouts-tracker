package dev.xrob0t.base.feature.session

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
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
 * The cue at the end of a rest, tested on a device.
 *
 * Instrumented because the crossing is a fact about a coroutine and a wall
 * clock running together: whether the tick fires at all, and whether it fires
 * once rather than every second afterwards, cannot be read off the source.
 */
@RunWith(AndroidJUnit4::class)
class RestChimeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sounds_once_when_the_rest_reaches_its_planned_length() {
        val cues = mount(planned = 2, startedAtUtcMillis = System.currentTimeMillis() - 1_200L)

        compose.waitUntil(TIMEOUT_MILLIS) { cues.get() > 0 }
        compose.mainClock.advanceTimeBy(3 * TICK)

        assertEquals("the cue must announce the crossing exactly once", 1, cues.get())
    }

    @Test
    fun stays_silent_while_the_rest_is_still_running() {
        val cues = mount(planned = 600, startedAtUtcMillis = System.currentTimeMillis())

        compose.mainClock.advanceTimeBy(3 * TICK)

        assertEquals("a rest that has not reached its plan must not cue", 0, cues.get())
    }

    @Test
    fun stays_silent_when_the_preceding_set_has_not_been_logged() {
        val cues = mount(planned = 1, startedAtUtcMillis = null)

        compose.mainClock.advanceTimeBy(3 * TICK)

        assertEquals("a rest that has not begun must not cue", 0, cues.get())
    }

    private fun mount(planned: Int, startedAtUtcMillis: Long?): AtomicInteger =
        AtomicInteger().also { cues ->
            compose.setContent {
                MaterialTheme {
                    RestCard(
                        step = rest(planned),
                        startedAtUtcMillis = startedAtUtcMillis,
                        actions = NO_ACTIONS,
                        onPlanReached = { cues.incrementAndGet() },
                    )
                }
            }
        }

    private fun rest(plannedSeconds: Int) = SessionStep.Rest.fromStorage(
        id = SessionStepId(1L),
        position = 1,
        blockIndex = 0,
        round = 1,
        planned = plannedSeconds.seconds,
        actualSeconds = null,
        isSkipped = false,
    )

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val TICK = 1_000L

        val NO_ACTIONS = SessionActions(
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
            onBack = {},
        )
    }
}
