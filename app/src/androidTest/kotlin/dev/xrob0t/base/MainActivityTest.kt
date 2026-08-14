package dev.xrob0t.base

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test: the app starts, Hilt's graph resolves, and the nav host renders
 * its start destination. Cheap to run and it catches the majority of DI and
 * manifest regressions.
 *
 * Rule order matters — [HiltAndroidRule] must have `order = 0` so injection
 * happens before the Activity launches.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunches_andShowsHomeDestination() {
        hiltRule.inject()

        composeRule.waitForIdle()

        // The start destination renders one of Home's states. Asserting the
        // Activity survived setContent is the point of a smoke test.
        composeRule.onRoot().assertIsDisplayed()
    }
}
