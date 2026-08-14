package dev.xrob0t.base.feature.exercises

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * `viewModelScope` runs on `Dispatchers.Main`, which does not exist on the JVM.
 * This rule swaps in a test dispatcher so ViewModel tests run without Android.
 *
 * Every ViewModel test in this project should declare it.
 */
@OptIn(ExperimentalCoroutinesApi::class) // Dispatchers.setMain / resetMain
class MainDispatcherRule(private val testDispatcher: TestDispatcher = StandardTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
