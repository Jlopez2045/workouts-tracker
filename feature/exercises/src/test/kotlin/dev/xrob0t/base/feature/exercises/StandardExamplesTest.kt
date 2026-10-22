package dev.xrob0t.base.feature.exercises

import dev.xrob0t.base.core.model.MachineSetup
import dev.xrob0t.base.core.model.SetupSlot
import dev.xrob0t.base.core.model.Tempo
import dev.xrob0t.base.feature.exercises.edit.SETUP_EXAMPLES
import dev.xrob0t.base.feature.exercises.edit.TEMPO_EXAMPLES
import org.junit.Assert.assertEquals
import org.junit.Test

/** An example the field would reject teaches the wrong format, so examples are parsed, not proofread. */
class StandardExamplesTest {
    @Test
    fun `every setup example is a line the setup field accepts, already canonical`() {
        SETUP_EXAMPLES.forEach { example ->
            val canonical = MachineSetup.parse(example.notation)?.notation()
            assertEquals("rejected or not canonical: ${example.notation}", example.notation, canonical)
        }
    }

    /** One per slot, in slot order: every key has been seen used before it is needed. */
    @Test
    fun `the setup examples show every slot once, in order`() {
        val slots = SETUP_EXAMPLES.map { example ->
            requireNotNull(MachineSetup.parse(example.notation)).slots.keys.single()
        }

        assertEquals(SetupSlot.entries, slots)
    }

    @Test
    fun `every tempo example is a line the tempo field accepts, already canonical`() {
        TEMPO_EXAMPLES.forEach { example ->
            val canonical = Tempo.parse(example.notation)?.notation()
            assertEquals("rejected or not canonical: ${example.notation}", example.notation, canonical)
        }
    }
}
