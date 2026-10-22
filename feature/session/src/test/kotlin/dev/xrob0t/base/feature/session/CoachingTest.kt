package dev.xrob0t.base.feature.session

import dev.xrob0t.base.core.model.Calibration
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseBrief
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.RoutineRef
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.Slot
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import dev.xrob0t.base.core.model.briefing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class CoachingTest {
    private val press = exercise(1, "Press")
    private val range = EffortTarget.Range(8, 12)
    private val step = Grams.ofKilograms(2.5)
    private val draft = SetDraft(reps = 10, weight = Grams.ofKilograms(60.0), seconds = null, rir = 2.0)
    private val slot = Slot(RoutineRef.ById(RoutineId(1L)), 0)

    @Suppress("LongParameterList") // A set is described by exactly these; a builder would only rename them.
    private fun set(
        id: Long,
        rir: Double? = null,
        reps: Int? = null,
        calibration: Calibration? = null,
        block: Int = 0,
        type: WorkSetType = WorkSetType.WORKING,
        planned: Double = 2.0,
        effort: EffortTarget = range,
    ) = SessionStep.Work.fromStorage(
        id = SessionStepId(id),
        position = id.toInt(),
        blockIndex = block,
        round = 1,
        exerciseId = press.id,
        prescribedExerciseId = press.id,
        type = type,
        effort = effort,
        load = LoadTarget.Rir(planned),
        result = reps?.let { SetResult(it, null, Grams.ofKilograms(60.0), rir, 1L, calibration) },
        isSkipped = false,
    )

    private fun today(vararg sets: SessionStep.Work) = sessionOf(SessionId(100), NOW, sets.toList(), finished = false)

    /** The workout screen's state, with [brief] read for the set on the card unless [readFor] says otherwise. */
    private fun coaching(
        session: WorkoutSession,
        brief: ExerciseBrief? = null,
        progression: ProgressionReadiness? = null,
        draft: SetDraft = this.draft,
        readFor: BriefKey? = null,
    ): Coaching {
        val state = SessionUiState(
            session = session,
            draft = draft,
            progression = progression,
            exerciseSteps = mapOf(press.id to step),
        )
        val key = readFor ?: requireNotNull(state.briefKey)
        return state.copy(brief = brief?.let { KeyedBrief(key, it) }).coaching()
    }

    /** Weekly sessions of the press at one load, each set short of a rep gain, ending last week. */
    private fun briefAfter(weeks: Int, reps: List<Int> = listOf(10, 9)): ExerciseBrief {
        val sessions = (0 until weeks).map { week ->
            val at = NOW - (weeks - week) * WEEK
            sessionOf(
                SessionId(week + 1L),
                at,
                reps.mapIndexed { i, count ->
                    SessionStep.Work.fromStorage(
                        SessionStepId(i + 1L), i, 0, 1, press.id, press.id, WorkSetType.WORKING, range,
                        LoadTarget.Rir(2.0), SetResult(count, null, Grams.ofKilograms(60.0), 2.0, at), false,
                    )
                },
            )
        }
        return TrainingHistory(
            sessions,
            mapOf(press.id to press),
        ).briefing(NOW, ZoneOffset.UTC).briefFor(press.id, slot)
    }

    @Test
    fun `two sets well under their planned reserve call for one step lighter`() {
        val cue = coaching(today(set(1, rir = 0.0, reps = 12), set(2, rir = 0.0, reps = 11), set(3)))
            .cues.filterIsInstance<Cue.TooHard>().single()

        assertEquals(2.0, cue.byReps, 1e-9)
        assertEquals(Grams.ofKilograms(57.5), cue.lighter)
    }

    /** One step from the load those sets were done at: taking it must not offer the next step down. */
    @Test
    fun `the lighter load, once taken, is not offered again`() {
        val taken = draft.copy(weight = Grams.ofKilograms(57.5))
        val cue = coaching(today(set(1, rir = 0.0, reps = 12), set(2, rir = 0.0, reps = 11), set(3)), draft = taken)
            .cues.filterIsInstance<Cue.TooHard>().single()

        assertNull(cue.lighter)
    }

    /** Failure is the point of a calibration set; it says nothing about the plan. */
    @Test
    fun `calibration sets do not count against the effort plan`() {
        val calibrated = set(2, rir = 0.0, reps = 12, calibration = Calibration(10, 2.0))

        assertTrue(coaching(today(set(1, rir = 0.0, reps = 12), calibrated, set(3))).cues.none { it is Cue.TooHard })
    }

    @Test
    fun `each set is held to its own plan, and only within its block`() {
        val heavyTops =
            today(set(1, rir = 0.0, reps = 5, planned = 0.0), set(2, rir = 0.0, reps = 5, planned = 0.0), set(3))
        val otherBlock = today(set(1, rir = 0.0, reps = 12), set(2, rir = 0.0, reps = 11), set(3, block = 1))

        assertTrue(coaching(heavyTops).cues.none { it is Cue.TooHard })
        assertTrue(coaching(otherBlock).cues.none { it is Cue.TooHard })
    }

    /** A reset load offered on a warm-up is one tap from the wrong set. */
    @Test
    fun `a warm-up gets no coaching`() {
        assertEquals(Coaching.NONE, coaching(today(set(1, type = WorkSetType.WARMUP)), briefAfter(weeks = 4)))
    }

    @Test
    fun `the last set invites a check when one is due, unless it is on or done already today`() {
        val due =
            ExerciseBrief(
                series = null,
                isRevised = false,
                sessionsBefore = 9,
                checks = emptyList(),
                isCalibrationDue = true,
            )
        val calibratedToday = set(1, rir = 0.0, reps = 12, calibration = Calibration(10, 2.0))

        assertTrue(Cue.Calibrate in coaching(today(set(1, rir = 2.0, reps = 10), set(2)), due).cues)
        assertFalse(Cue.Calibrate in coaching(today(set(1)), due, draft = draft.toggleCalibration()).cues)
        assertFalse(Cue.Calibrate in coaching(today(calibratedToday, set(2)), due).cues)
    }

    @Test
    fun `three flat sessions say hold, and the banner gives way`() {
        val coaching = coaching(today(set(1)), briefAfter(weeks = 3))

        assertEquals(3, coaching.cues.filterIsInstance<Cue.Hold>().single().sessions)
        assertFalse(coaching.showsBanner)
    }

    @Test
    fun `four flat sessions reset a tenth off`() {
        val reset = coaching(today(set(1)), briefAfter(weeks = 4)).cues.filterIsInstance<Cue.Reset>().single()

        assertEquals(Grams.ofKilograms(52.5), reset.to)
    }

    @Test
    fun `the aim is last time at this load, and the range's floor at a new one`() {
        val brief = briefAfter(weeks = 2)

        assertEquals(Aim.Beat(Grams.ofKilograms(60.0), listOf(10, 9)), coaching(today(set(1)), brief).aim)
        assertEquals(
            Aim.NewLoad(Grams.ofKilograms(62.5), 8),
            coaching(today(set(1)), brief, draft = draft.copy(weight = Grams.ofKilograms(62.5))).aim,
        )
    }

    /** A hold counted in seconds today has no reps to beat, whatever was logged in this slot before. */
    @Test
    fun `a set outside a rep range gets no aim and no flat-run cue`() {
        val coaching = coaching(today(set(1, effort = EffortTarget.Timed(30))), briefAfter(weeks = 4))

        assertNull(coaching.aim)
        assertTrue(coaching.cues.none { it is Cue.Hold || it is Cue.Reset })
    }

    @Test
    fun `a new exercise is settling`() {
        assertEquals(SeriesStatus.Settling(session = 3), coaching(today(set(1)), briefAfter(weeks = 2)).status)
    }

    /** A brief still being read for the set before is no brief at all, never that set's cues under this one. */
    @Test
    fun `a brief read for another set is not shown`() {
        val elsewhere = BriefKey(exercise(2, "Row").id, slot)

        assertEquals(null, coaching(today(set(1)), briefAfter(weeks = 4), readFor = elsewhere).status)
    }

    private fun sessionOf(id: SessionId, at: Long, steps: List<SessionStep>, finished: Boolean = true) =
        WorkoutSession.fromStorage(
            id = id,
            routineId = RoutineId(1L),
            routineName = "Push",
            startedAtUtcMillis = at,
            finishedAtUtcMillis = if (finished) at + HOUR else null,
            notes = "",
            steps = steps,
        )

    private companion object {
        const val NOW = 1_760_000_000_000L
        const val HOUR = 60L * 60 * 1_000
        const val WEEK = 7L * 24 * HOUR
    }
}
