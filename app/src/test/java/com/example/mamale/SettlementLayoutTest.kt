package com.example.mamale

import com.example.mamale.domain.Payment
import com.example.mamale.domain.settle
import com.example.mamale.ui.flowBands
import org.junit.Assert.*
import org.junit.Test

class SettlementLayoutTest {
    @Test
    fun noCrossingsOrLostTransfers() {
        for (a in -3L..3L) for (b in -3L..3L) for (c in -3L..3L) {
            val transfers = settle(listOf(a, b, c, -a - b - c))
            val bands = flowBands(transfers, 96f)
            assertEquals(transfers.size, bands.size)
            assertEquals(transfers.toSet(), bands.map { it.payment }.toSet())
            bands.zipWithNext().forEach { (x, y) ->
                val distance = (x.width + y.width) / 2
                assertTrue(y.start - x.start >= distance - .001f)
                assertTrue(y.end - x.end >= distance - .001f)
                assertTrue((y.start + y.end - x.start - x.end) / 2 > 28f)
            }
        }
    }

    @Test
    fun extremeAmountsStayVisible() {
        val bands = flowBands(listOf(Payment(0, 1, Long.MAX_VALUE), Payment(2, 3, 1)), 96f)
        assertTrue(bands.first().width.isFinite())
        assertTrue(bands.last().width >= 4f)
    }
}
