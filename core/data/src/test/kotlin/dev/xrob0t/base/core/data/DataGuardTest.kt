package dev.xrob0t.base.core.data

import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.Telemetry
import dev.xrob0t.base.core.observability.TelemetryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Records what it was told, which is the only way to assert that reporting
 * happens at all — the thing an integration like this silently stops doing.
 */
private class RecordingTelemetry : Telemetry {
    val failures = mutableListOf<Pair<String, Throwable>>()

    override fun reportFailure(operation: String, cause: Throwable, context: Map<String, String>) {
        failures += operation to cause
    }

    override fun breadcrumb(category: String, message: String, data: Map<String, String>) = Unit

    override suspend fun <T> span(operation: String, description: String?, block: suspend () -> T): T = block()

    override fun log(level: TelemetryLevel, message: String, attributes: Map<String, String>) = Unit

    override fun count(metric: String, tags: Map<String, String>) = Unit

    override fun distribution(metric: String, value: Double, unit: String?, tags: Map<String, String>) = Unit

    override fun setTag(key: String, value: String) = Unit
}

class DataGuardTest {
    private val telemetry = RecordingTelemetry()
    private val guard = DataGuard(telemetry)

    @Test
    fun `a successful block is returned untouched and reports nothing`() = runTest {
        val result = guard.attempt("test.op") { DataResult.Success(42) }

        assertEquals(DataResult.Success(42), result)
        assertTrue(telemetry.failures.isEmpty())
    }

    @Test
    fun `an unexpected throw becomes a failure and is reported once`() = runTest {
        val boom = IllegalStateException("boom")

        val result = guard.attempt<Int>("test.op") { throw boom }

        assertEquals(DataResult.Failure(DataError.Unexpected(boom)), result)
        assertEquals(listOf("test.op" to boom), telemetry.failures)
    }

    /**
     * The defect the old `runCatching` had. A screen closing mid-write must not
     * look like a bug — and must not be swallowed into a result, because the
     * coroutine it belongs to has already been cancelled.
     */
    @Test
    fun `cancellation propagates and is never reported`() = runTest {
        var thrown: Throwable? = null

        try {
            guard.attempt<Int>("test.op") { throw CancellationException("navigated away") }
        } catch (cancellation: CancellationException) {
            thrown = cancellation
        }

        assertTrue("cancellation should propagate", thrown is CancellationException)
        assertTrue("cancellation is not a bug", telemetry.failures.isEmpty())
    }

    @Test
    fun `a failure carries the operation it came from`() {
        val boom = RuntimeException("boom")

        guard.failure("routine.save", boom)

        assertEquals("routine.save", telemetry.failures.single().first)
    }
}
