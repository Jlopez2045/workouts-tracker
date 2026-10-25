package dev.xrob0t.base.feature.session

import dev.xrob0t.base.core.alarm.RestAlarm
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.RunningRest
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.WorkoutSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * The alarm follows the workout in progress, and nothing else: not a screen, not a
 * workout opened from history, not a read that failed.
 */
@OptIn(ExperimentalCoroutinesApi::class) // UnconfinedTestDispatcher
class RestAlarmSyncTest {
    private val squat = work(id = 1, exerciseId = 1)
    private val rest = SessionStep.Rest.fromStorage(SessionStepId(2), 2, 0, 1, 90.seconds, null, false)
    private val nextSquat = work(id = 3, exerciseId = 1)

    private val beforeTheSet = session(listOf(squat, rest, nextSquat))
    private val resting = session(listOf(squat.logged(), rest, nextSquat))
    private val rested = session(listOf(squat.logged(), rest.taken(95), nextSquat))

    private val active = MutableStateFlow<DataResult<WorkoutSession?>>(DataResult.Success(beforeTheSet))
    private val alarm = RecordingRestAlarm()

    @Test
    fun `logging the set before a rest arms the alarm for that rest`() = sync {
        active.value = DataResult.Success(resting)

        assertEquals(listOf("arm ${RunningRest(rest.id, 1L, 90.seconds)}"), alarm.calls)
    }

    @Test
    fun `logging the rest disarms it`() = sync {
        active.value = DataResult.Success(resting)
        active.value = DataResult.Success(rested)

        assertEquals("disarm", alarm.calls.last())
    }

    /** Finishing mid-rest leaves no session in progress, which is as final as logging it. */
    @Test
    fun `ending the workout mid-rest disarms it`() = sync {
        active.value = DataResult.Success(resting)
        active.value = DataResult.Success(null)

        assertEquals("disarm", alarm.calls.last())
    }

    @Test
    fun `a failed read says nothing about the rest, so its alarm stands`() = sync {
        active.value = DataResult.Success(resting)
        active.value = DataResult.Failure(DataError.Unexpected(IllegalStateException("disk")))

        assertEquals(1, alarm.calls.size)
    }

    /** Every logged set re-emits the session; only a change of rest is news to the alarm. */
    @Test
    fun `the same rest is armed once however often the session is re-read`() = sync {
        active.value = DataResult.Success(resting)
        active.value = DataResult.Success(session(resting.steps))

        assertEquals(1, alarm.calls.size)
    }

    @Test
    fun `starting outside a workout touches nothing`() {
        active.value = DataResult.Success(null)

        sync { assertEquals(emptyList<String>(), alarm.calls) }
    }

    private fun sync(block: TestScope.() -> Unit) = runTest {
        val sessions = object : SessionRepository by FakeSessionRepository(emptyList()) {
            override fun observeActive() = active
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { RestAlarmSync(sessions, alarm).run() }
        block()
    }

    private fun SessionStep.Work.logged() =
        work(id = id.value, exerciseId = exerciseId.value, result = result(8, 100.0))

    private fun SessionStep.Rest.taken(seconds: Int) =
        SessionStep.Rest.fromStorage(id, position, blockIndex, round, planned, seconds, isSkipped)

    private class RecordingRestAlarm : RestAlarm {
        val calls = mutableListOf<String>()

        override val isRinging: StateFlow<Boolean> = MutableStateFlow(false)

        override fun arm(rest: RunningRest) {
            calls += "arm $rest"
        }

        override fun disarm() {
            calls += "disarm"
        }

        override fun silence() {
            calls += "silence"
        }
    }
}
