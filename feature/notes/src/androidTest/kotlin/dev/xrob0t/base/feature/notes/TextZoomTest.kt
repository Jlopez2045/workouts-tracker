package dev.xrob0t.base.feature.notes

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The pinch, tested with two real fingers.
 *
 * Instrumented because a gesture is the one thing that cannot be reasoned about
 * from the outside: whether a second pointer is seen, whether the events are
 * claimed, and whether one finger is left alone are all answered by the touch
 * system rather than by the code reading correctly.
 */
@RunWith(AndroidJUnit4::class)
class TextZoomTest {
    @get:Rule
    val compose = createComposeRule()

    private var settled: Float? = null

    private fun content() {
        compose.setContent {
            PinchToZoomText(
                initialScale = 1f,
                onScaleSettled = { settled = it },
                modifier = Modifier.fillMaxSize().testTag(SURFACE),
            ) {
                Text("elbows lead, thumbs down", Modifier.testTag(WORDS))
            }
        }
    }

    @Test
    fun pinching_apart_grows_the_words() {
        content()
        val before = compose.onNodeWithTag(WORDS).fetchSemanticsNode().size.height

        compose.onNodeWithTag(SURFACE).performTouchInput {
            pinch(
                start0 = center + Offset(-40f, 0f),
                end0 = center + Offset(-260f, 0f),
                start1 = center + Offset(40f, 0f),
                end1 = center + Offset(260f, 0f),
            )
        }
        compose.waitForIdle()

        assertTrue("the text should be taller after a pinch out", compose.onNodeWithTag(WORDS).height() > before)
        assertTrue("the settled size should be reported: $settled", (settled ?: 0f) > 1f)
    }

    @Test
    fun pinching_together_shrinks_them_again() {
        content()
        val before = compose.onNodeWithTag(WORDS).fetchSemanticsNode().size.height

        compose.onNodeWithTag(SURFACE).performTouchInput {
            pinch(
                start0 = center + Offset(-260f, 0f),
                end0 = center + Offset(-40f, 0f),
                start1 = center + Offset(260f, 0f),
                end1 = center + Offset(40f, 0f),
            )
        }
        compose.waitForIdle()

        assertTrue("the text should be shorter after a pinch in", compose.onNodeWithTag(WORDS).height() < before)
        assertTrue("the settled size should be reported: $settled", (settled ?: 1f) < 1f)
    }

    /** One finger belongs to the list underneath: scrolling and selecting must survive. */
    @Test
    fun one_finger_changes_nothing() {
        content()
        val before = compose.onNodeWithTag(WORDS).fetchSemanticsNode().size.height

        compose.onNodeWithTag(SURFACE).performTouchInput { swipeUp() }
        compose.onNodeWithTag(SURFACE).performTouchInput { longClick() }
        compose.waitForIdle()

        assertEquals(before, compose.onNodeWithTag(WORDS).height())
        assertEquals(null, settled)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.height() = fetchSemanticsNode().size.height

    private companion object {
        const val SURFACE = "zoom:surface"
        const val WORDS = "zoom:words"
    }
}
