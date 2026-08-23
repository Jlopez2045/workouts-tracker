package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The notation is an interchange format, so these assert the exact text.
 *
 * Every case in `RoutineBlock`'s table of shapes appears here: the point of the
 * format is that a drop set never collapses into a lie like `3 × 8`.
 */
class RoutineNotationTest {
    private val bench = ExerciseId(1)
    private val fly = ExerciseId(2)
    private val names = mapOf(bench to "Barbell Bench Press", fly to "Cable Fly")

    @Test
    fun `straight sets collapse into the conventional form`() {
        val routine = routine(
            block(
                work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Absolute(Grams.ofKilograms(60.0))),
                rest(120),
                work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Absolute(Grams.ofKilograms(60.0))),
                rest(120),
                work(effort = EffortTarget.Range(8, 12), load = LoadTarget.Absolute(Grams.ofKilograms(60.0))),
            ),
        )

        assertEquals(
            """
            Push A
            1 exercise · 3 sets · ~5 min

            A. Barbell Bench Press
               3 × 8–12 @ 60 kg, rest 2:00
            """.trimIndent(),
            routine.toNotation(names),
        )
    }

    /** The case collapsing must never swallow: same exercise, falling load, no rest. */
    @Test
    fun `a drop set keeps every load`() {
        val routine = routine(
            block(
                work(load = LoadTarget.Absolute(Grams.ofKilograms(60.0))),
                work(load = LoadTarget.Absolute(Grams.ofKilograms(50.0)), type = WorkSetType.DROP),
                work(load = LoadTarget.Absolute(Grams.ofKilograms(40.0)), type = WorkSetType.DROP),
            ),
        )

        assertEquals(
            """
            A. Barbell Bench Press
               1 × 8 @ 60 kg
               1 × 8 @ 50 kg (drop)
               1 × 8 @ 40 kg (drop)
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    /** Each pass is printed, because each pass can now differ from the last. */
    @Test
    fun `a superset is lettered and prints every pass`() {
        val routine = routine(
            block(
                work(exercise = bench, effort = EffortTarget.Range(8, 12)),
                work(exercise = fly, effort = EffortTarget.Range(8, 12), load = LoadTarget.Rir(2.0)),
                rest(180),
                work(exercise = bench, effort = EffortTarget.Range(8, 12)),
                work(exercise = fly, effort = EffortTarget.Range(8, 12), load = LoadTarget.Rir(0.0)),
            ),
        )

        assertEquals(
            """
            A. Barbell Bench Press + Cable Fly — superset
               A1 Barbell Bench Press — 1 × 8–12
               A2 Cable Fly — 1 × 8–12 @ 2 RIR
               rest 3:00
               A1 Barbell Bench Press — 1 × 8–12
               A2 Cable Fly — 1 × 8–12 @ 0 RIR
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    /** A mechanical drop set: different exercises, no rest, so no round rest either. */
    @Test
    fun `a mechanical drop set reads as a chain`() {
        val routine = routine(block(work(exercise = bench), work(exercise = fly)))

        assertEquals(
            """
            A. Barbell Bench Press + Cable Fly — superset
               A1 Barbell Bench Press — 1 × 8
               A2 Cable Fly — 1 × 8
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    @Test
    fun `a differing rest breaks the run rather than being averaged away`() {
        val routine = routine(block(work(), rest(120), work(), rest(60), work()))

        assertEquals(
            """
            A. Barbell Bench Press
               1 × 8
               rest 2:00
               2 × 8, rest 1:00
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    @Test
    fun `warmups are marked and block notes are carried`() {
        val routine = routine(
            block(
                work(type = WorkSetType.WARMUP, effort = EffortTarget.Exactly(5)),
                work(effort = EffortTarget.AsManyAsPossible),
                notes = "elbows tucked",
            ),
        )

        assertEquals(
            """
            A. Barbell Bench Press
               1 × 5 (warm-up)
               1 × AMRAP
               Note: elbows tucked
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    @Test
    fun `intervals and cardio units survive`() {
        val routine = routine(
            block(
                work(effort = EffortTarget.Timed(30), load = LoadTarget.Unspecified),
                rest(30),
                work(effort = EffortTarget.Timed(30), load = LoadTarget.Unspecified),
                rest(30),
                work(effort = EffortTarget.Timed(30), load = LoadTarget.Unspecified),
            ),
        )

        assertEquals(
            """
            A. Barbell Bench Press
               3 × 30s, rest 0:30
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    @Test
    fun `blocks are lettered in order and routine notes come last`() {
        val routine = routine(
            block(work()),
            block(work(exercise = fly)),
            notes = "session notes",
        )

        assertEquals(
            """
            A. Barbell Bench Press
               1 × 8

            B. Cable Fly
               1 × 8

            session notes
            """.trimIndent(),
            routine.toNotation(names).substringAfter("\n\n"),
        )
    }

    @Test
    fun `the headline counts singular and plural correctly`() {
        val one = routine(block(work())).toNotation(names).lines()[1]
        val many = routine(block(work(), work(exercise = fly))).toNotation(names).lines()[1]

        assertEquals("1 exercise · 1 set · ~0 min", one)
        assertEquals("2 exercises · 2 sets · ~1 min", many)
    }

    private fun routine(vararg blocks: RoutineBlock, notes: String = "") = Routine.fromStorage(
        id = RoutineId(1),
        name = "Push A",
        notes = notes,
        isArchived = false,
        blocks = blocks.toList(),
    )

    private var blockPosition = 0

    private fun block(vararg steps: RoutineStep, notes: String = "") = RoutineBlock.fromStorage(
        id = RoutineBlockId(1),
        position = blockPosition++,
        label = "",
        notes = notes,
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

    private fun RoutineStep.at(position: Int): RoutineStep = when (this) {
        is RoutineStep.Work ->
            RoutineStep.Work.fromStorage(id, position, exerciseId, type, effort, load)

        is RoutineStep.Rest -> RoutineStep.Rest.fromStorage(id, position, duration)
    }
}
