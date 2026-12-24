package com.example.mamale

import com.example.mamale.ui.ScoreRange
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreRangeTest {
    @Test
    fun largeTotalsRetainSmallChanges() {
        val start = Long.MAX_VALUE.toBigInteger()
        val range = ScoreRange(start, start + 2.toBigInteger())
        assertEquals(1f, range.position(start))
        assertEquals(.5f, range.position(start.inc()))
        assertEquals(0f, range.position(start + 2.toBigInteger()))
        assertEquals(.5f, ScoreRange(start, start).position(start))
    }
}
