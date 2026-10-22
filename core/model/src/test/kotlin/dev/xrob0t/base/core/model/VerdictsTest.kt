package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerdictsTest {
    /** Part XVIII §C.2's own table: 6.7% for three against three, 4.8% for six against six. */
    @Test
    fun `the thresholds are the book's`() {
        assertEquals(0.0672, BlockComparison(3, 100.0, 100.0).threshold, 1e-4)
        assertEquals(0.0475, BlockComparison(6, 100.0, 100.0).threshold, 1e-4)
    }

    @Test
    fun `the blocks are the last two, at most six sessions each`() {
        val twelve = (1..12).map(Int::toDouble)

        assertEquals(BlockComparison(6, 3.5, 9.5), BlockComparison.of(twelve))
        assertEquals(4, BlockComparison.of((1..9).map(Int::toDouble))?.size)
        assertNull(BlockComparison.of((1..5).map(Int::toDouble)))
    }

    @Test
    fun `a change inside the threshold is no clear change`() {
        assertEquals(Verdict.UP, BlockComparison(6, 100.0, 105.0).verdict)
        assertEquals(Verdict.FLAT, BlockComparison(6, 100.0, 104.0).verdict)
        assertEquals(Verdict.DOWN, BlockComparison(6, 100.0, 95.0).verdict)
    }

    /** The research's figure for a 42-series routine, from the exact binomial. */
    @Test
    fun `breadth needs 27 of 42`() {
        assertEquals(27, binomialThreshold(42))
        assertEquals(15, binomialThreshold(20))
        assertEquals(5, binomialThreshold(5))
    }

    /** Even four out of four happens one time in sixteen by chance. */
    @Test
    fun `four series or fewer can never reach a verdict`() {
        assertNull(binomialThreshold(4))
        assertNull(binomialThreshold(0))
        assertEquals(BreadthVerdict.TOO_EARLY, Breadth(up = 4, down = 0).verdict)
    }

    @Test
    fun `the count decides the programme's verdict`() {
        assertEquals(BreadthVerdict.PROGRESSING, Breadth(up = 27, down = 15).verdict)
        assertEquals(BreadthVerdict.DECLINING, Breadth(up = 15, down = 27).verdict)
        assertEquals(BreadthVerdict.NO_VERDICT, Breadth(up = 22, down = 20).verdict)
    }
}
