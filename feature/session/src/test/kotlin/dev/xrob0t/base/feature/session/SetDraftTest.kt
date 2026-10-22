package dev.xrob0t.base.feature.session

import dev.xrob0t.base.core.model.Calibration
import dev.xrob0t.base.core.model.Grams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetDraftTest {
    private val stop = SetDraft(reps = 10, weight = Grams(60_000), seconds = null, rir = 2.0)

    @Test
    fun `an ordinary set is logged as drafted`() {
        val result = stop.toResult(NOW)

        assertEquals(10, result.reps)
        assertEquals(2.0, result.rir!!, 0.0)
        assertNull(result.calibration)
    }

    /** Calibrating starts where the prediction says failure is: ten done and two left is twelve. */
    @Test
    fun `switching calibration on starts failure at the predicted reps`() {
        assertEquals(12, stop.toggleCalibration().failureReps)
        assertNull(stop.toggleCalibration().toggleCalibration().failureReps)
    }

    @Test
    fun `a calibration set records failure, at no reps left, with its stop and prediction`() {
        val result = stop.toggleCalibration().withFailureReps(13).toResult(NOW)

        assertEquals(13, result.reps)
        assertEquals(0.0, result.rir!!, 0.0)
        assertEquals(Calibration(stopReps = 10, predictedRir = 2.0), result.calibration)
    }

    /** Without a prediction there is nothing to check, but the reps to failure still happened. */
    @Test
    fun `going to failure without a prediction still logs the reps reached`() {
        val result = stop.copy(rir = null).toggleCalibration().withFailureReps(14).toResult(NOW)

        assertEquals(14, result.reps)
        assertNull(result.calibration)
    }

    @Test
    fun `failure can never be set before the stop, and moves when the stop passes it`() {
        val calibrating = stop.toggleCalibration()

        assertEquals(10, calibrating.withFailureReps(7).failureReps)
        assertEquals(15, calibrating.withReps(15).failureReps)
    }

    @Test
    fun `a calibration set reopens with its stop, prediction and failure in place`() {
        val reopened = stop.toggleCalibration().withFailureReps(13).toResult(NOW).toDraft()

        assertEquals(stop.copy(failureReps = 13), reopened)
    }

    private companion object {
        const val NOW = 1_760_000_000_000L
    }

    /** The rule is the type's, not each helper's: a draft with failure before its stop cannot exist. */
    @Test(expected = IllegalArgumentException::class)
    fun `a draft cannot hold failure before its stop`() {
        stop.copy(failureReps = 8)
    }

    @Test
    fun `lowering the stop leaves failure where it was`() {
        assertEquals(12, stop.toggleCalibration().plusReps(-2).failureReps)
    }

    @Test
    fun `an ordinary result reopens as an ordinary draft`() {
        assertEquals(stop, stop.toResult(nowUtcMillis = 1L).toDraft())
    }
}
