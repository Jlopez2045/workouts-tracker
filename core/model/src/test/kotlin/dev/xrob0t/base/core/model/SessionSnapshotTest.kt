package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class SessionSnapshotTest {
    private val bench = ExerciseId(1)

    @Test
    fun `a plain block copies its steps once`() {
        val steps = routine(block(work(), rest(120), work())).toSessionSteps()

        assertEquals(3, steps.size)
        assertEquals(listOf(0, 1, 2), steps.map(SessionStep::position))
        assertTrue(steps.all { it.round == 1 })
    }

    /** The decision that makes the cursor a plain index. */
    @Test
    fun `every step is copied in order, rests included`() {
        val steps = routine(block(work(), rest(90), work(), rest(90), work())).toSessionSteps()

        assertEquals(5, steps.size)
        assertEquals(listOf(0, 1, 2, 3, 4), steps.map(SessionStep::position))
        assertEquals(3, steps.filterIsInstance<SessionStep.Work>().size)
        assertEquals(2, steps.filterIsInstance<SessionStep.Rest>().size)
    }

    /**
     * A rest as the final step happens once, at the end. Under the old round
     * multiplier this was impossible: a trailing rest repeated after every round,
     * so "rest longer after the last set" could not be written down at all.
     */
    @Test
    fun `a rest at the end of a block happens once`() {
        val steps = routine(block(work(), rest(60), work(), rest(180))).toSessionSteps()

        assertEquals(4, steps.size)
        assertTrue(steps.last() is SessionStep.Rest)
        assertEquals(
            listOf(60, 180),
            steps.filterIsInstance<SessionStep.Rest>().map {
                it.planned.inWholeSeconds.toInt()
            },
        )
    }

    /** Every set is its own step, so each can be prescribed differently. */
    @Test
    fun `sets in one block can carry different prescriptions`() {
        val steps = routine(
            block(
                work(load = LoadTarget.Rir(2.0)),
                rest(60),
                work(load = LoadTarget.Rir(0.0)),
            ),
        ).toSessionSteps().filterIsInstance<SessionStep.Work>()

        assertEquals(listOf(LoadTarget.Rir(2.0), LoadTarget.Rir(0.0)), steps.map { it.load })
    }

    @Test
    fun `the prescribed exercise is remembered so a swap is detectable`() {
        val step = routine(block(work())).toSessionSteps().first() as SessionStep.Work

        assertFalse(step.isSwapped)
        assertEquals(bench, step.prescribedExerciseId)
    }

    @Test
    fun `the cursor walks settled steps and stops at the end`() {
        val session = session(routine(block(work(), work())).toSessionSteps())

        assertEquals(0, session.cursor)

        val logged = session.withResult(0)
        assertEquals(1, logged.cursor)

        // A skip settles a step too, or the cursor would park on it forever.
        val skipped = logged.withSkip(1)
        assertNull(skipped.cursor)
        assertEquals(1, skipped.completedSets)
        assertEquals(2, skipped.plannedSets)
        assertEquals(0.5f, skipped.adherence, 0.001f)
    }

    @Test
    fun `volume load counts working sets and ignores warmups`() {
        val steps = routine(
            block(
                work(type = WorkSetType.WARMUP),
                work(),
            ),
        ).toSessionSteps()

        val session = session(steps).withResult(0, reps = 10, kilos = 40.0).withResult(1, reps = 5, kilos = 100.0)

        assertEquals(500_000L, session.volumeLoad)
    }

    @Test
    fun `the draft prefills from the last performance, not the plan`() {
        val step = routine(
            block(work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Absolute(Grams.ofKilograms(60.0)))),
        ).toSessionSteps().first() as SessionStep.Work

        val fromPlan = step.suggest(previous = null)
        assertEquals(12, fromPlan.reps)
        assertEquals(Grams.ofKilograms(60.0), fromPlan.weight)

        val last = SetResult(reps = 9, weight = Grams.ofKilograms(65.0), completedAtUtcMillis = 1L)
        val fromHistory = step.suggest(previous = last)
        assertEquals(9, fromHistory.reps)
        assertEquals(Grams.ofKilograms(65.0), fromHistory.weight)
    }

    /** An RIR target names an effort, not kilos — the app must not invent a number. */
    @Test
    fun `an RIR prescription leaves the weight empty`() {
        val step = routine(block(work(load = LoadTarget.Rir(2.0)))).toSessionSteps().first() as SessionStep.Work

        assertNull(step.suggest(previous = null).weight)
    }

    /**
     * The reference has to be a like-for-like comparison, or it prefills the
     * working set with the warm-up's load.
     */
    @Test
    fun `the lookup names the set type and the routine it came from`() {
        val session = session(
            routine(block(work(type = WorkSetType.WARMUP), work(), work())).toSessionSteps(),
        )

        val lookup = session.lookupFor(session.workSteps.first())

        assertEquals(WorkSetType.WARMUP, lookup.step.type)
        assertEquals(bench, lookup.step.exerciseId)
        assertEquals(RoutineId(1), lookup.routineId)
    }

    /**
     * The fence that stops a ramp's first rung prefilling its second: same
     * exercise, same type, deliberately different instructions.
     */
    @Test
    fun `sets are interchangeable only when the plan asked the same of both`() {
        val steps = routine(
            block(
                work(effort = EffortTarget.Exactly(10), load = LoadTarget.Absolute(Grams.ofKilograms(27.0))),
                work(effort = EffortTarget.Exactly(3), load = LoadTarget.Absolute(Grams.ofKilograms(45.0))),
                work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Rir(0.0)),
                work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Rir(0.0)),
            ),
        ).toSessionSteps().filterIsInstance<SessionStep.Work>()

        assertFalse(steps[0].hasSamePrescriptionAs(steps[1]))
        assertTrue(steps[2].hasSamePrescriptionAs(steps[3]))
    }

    @Test
    fun `a set is numbered among its own kind, not among every set of the exercise`() {
        val session = session(
            routine(block(work(type = WorkSetType.WARMUP), work(), work(), work())).toSessionSteps(),
        )

        // The warm-up is the first warm-up, and the last working set is the
        // third working set — not the fourth set of the exercise.
        assertEquals(0, session.lookupFor(session.workSteps[0]).ordinal)
        assertEquals(0, session.lookupFor(session.workSteps[1]).ordinal)
        assertEquals(2, session.lookupFor(session.workSteps[3]).ordinal)
    }

    /** A superset interleaves two exercises; each counts its own sets. */
    @Test
    fun `each exercise in a block is numbered separately`() {
        val other = ExerciseId(2)
        val session = session(
            routine(
                block(work(), work(exercise = other), rest(60), work(), work(exercise = other)),
            ).toSessionSteps(),
        )

        assertEquals(1, session.lookupFor(session.workSteps.last { it.exerciseId == other }).ordinal)
        assertEquals(1, session.lookupFor(session.workSteps.last { it.exerciseId == bench }).ordinal)
    }

    // --- helpers -------------------------------------------------------------

    private var position = 0

    private fun routine(vararg blocks: RoutineBlock) = Routine.fromStorage(
        id = RoutineId(1),
        name = "Push A",
        notes = "",
        isArchived = false,
        blocks = blocks.toList(),
    )

    private fun block(vararg steps: RoutineStep) = RoutineBlock.fromStorage(
        id = RoutineBlockId(1),
        position = position++,
        label = "",
        notes = "",
        defaultRest = Duration.ZERO,
        steps = steps.mapIndexed { index, step -> step.at(index) },
    )

    private fun work(
        exercise: ExerciseId = bench,
        type: WorkSetType = WorkSetType.WORKING,
        effort: EffortTarget = EffortTarget.Exactly(8),
        load: LoadTarget = LoadTarget.Unspecified,
    ) = RoutineStep.Work.fromStorage(RoutineStepId.NONE, 0, exercise, type, effort, load)

    private fun rest(seconds: Int) = RoutineStep.Rest.fromStorage(RoutineStepId.NONE, 0, seconds.seconds)

    private fun RoutineStep.at(index: Int): RoutineStep = when (this) {
        is RoutineStep.Work -> RoutineStep.Work.fromStorage(id, index, exerciseId, type, effort, load)
        is RoutineStep.Rest -> RoutineStep.Rest.fromStorage(id, index, duration)
    }

    private fun session(steps: List<SessionStep>) = WorkoutSession.fromStorage(
        id = SessionId(1),
        routineId = RoutineId(1),
        routineName = "Push A",
        startedAtUtcMillis = 0L,
        finishedAtUtcMillis = null,
        notes = "",
        steps = steps,
    )

    private fun WorkoutSession.withResult(index: Int, reps: Int = 8, kilos: Double = 0.0): WorkoutSession {
        val step = steps[index] as SessionStep.Work
        val updated = SessionStep.Work.fromStorage(
            step.id, step.position, step.blockIndex, step.round, step.exerciseId, step.prescribedExerciseId,
            step.type, step.effort, step.load,
            SetResult(reps = reps, weight = Grams.ofKilograms(kilos), completedAtUtcMillis = 1L),
            isSkipped = false,
        )
        return replace(index, updated)
    }

    private fun WorkoutSession.withSkip(index: Int): WorkoutSession {
        val step = steps[index] as SessionStep.Work
        val updated = SessionStep.Work.fromStorage(
            step.id, step.position, step.blockIndex, step.round, step.exerciseId, step.prescribedExerciseId,
            step.type, step.effort, step.load, null, isSkipped = true,
        )
        return replace(index, updated)
    }

    private fun WorkoutSession.replace(index: Int, step: SessionStep) = WorkoutSession.fromStorage(
        id,
        routineId,
        routineName,
        startedAtUtcMillis,
        finishedAtUtcMillis,
        notes,
        steps.toMutableList().also { it[index] = step },
    )
}
