package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.indexes.IndexNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class IndexNumbersTest {
    private fun refuses(block: () -> Unit) {
        try { block(); fail("expected a CalcException") } catch (e: CalcException) { }
    }

    @Test
    fun singleItem() {
        assertEquals(125.0, IndexNumbers.index(40.0, 50.0), 1e-9)
        assertEquals(50.0, IndexNumbers.price(40.0, 125.0), 1e-9)
        assertEquals(40.0, IndexNumbers.basePrice(50.0, 125.0), 1e-9)
        assertEquals(25.0, IndexNumbers.percentChange(125.0), 1e-9)
        refuses { IndexNumbers.index(0.0, 5.0) }
        refuses { IndexNumbers.basePrice(5.0, 0.0) }
    }

    @Test
    fun compositeIndex() {
        val result = IndexNumbers.composite(
            listOf(
                IndexNumbers.Item(10.0, 12.0, 3.0),  // 120
                IndexNumbers.Item(20.0, 25.0, 2.0),  // 125
                IndexNumbers.Item(5.0, 6.0, 1.0),    // 120
            ),
        )
        assertEquals(120.0, result.rows[0].index, 1e-9)
        assertEquals(250.0, result.rows[1].weighted, 1e-9)
        assertEquals(6.0, result.sumWeights, 1e-9)
        assertEquals(730.0, result.sumWeighted, 1e-9)
        assertEquals(730.0 / 6, result.value, 1e-9)
        refuses { IndexNumbers.composite(emptyList()) }
        refuses { IndexNumbers.composite(listOf(IndexNumbers.Item(1.0, 2.0, 0.0))) }
    }

    @Test
    fun missingValue() {
        // Indices 120, 130, x with weights 2, 3, 5 give a composite of 127: x = 127.0 * 10 - 240 - 390 = 640 / 5 = 128
        val index = IndexNumbers.missing(listOf(120.0 to 2.0, 130.0 to 3.0, null to 5.0), 127.0)
        assertEquals("Index of row 3", index.name)
        assertEquals(128.0, index.value, 1e-9)
        // The same table with the weight of row 3 unknown: it must come back as 5
        val weight = IndexNumbers.missing(listOf(120.0 to 2.0, 130.0 to 3.0, 128.0 to null), 127.0)
        assertEquals("Weight of row 3", weight.name)
        assertEquals(5.0, weight.value, 1e-9)
        refuses { IndexNumbers.missing(listOf(120.0 to 2.0, 130.0 to 3.0), 127.0) }
        refuses { IndexNumbers.missing(listOf(null to 2.0, null to 3.0), 127.0) }
        refuses { IndexNumbers.missing(listOf(120.0 to 2.0, 127.0 to null), 127.0) }
    }

    @Test
    fun chainsAndRebasing() {
        assertEquals(132.0, IndexNumbers.chain(120.0, 110.0), 1e-9)
        val rebased = IndexNumbers.rebase(listOf(100.0, 110.0, 132.0), 1)
        assertEquals(listOf(100.0 / 1.1, 100.0, 120.0).map { Math.round(it * 1e6) / 1e6 }, rebased.map { Math.round(it * 1e6) / 1e6 })
        refuses { IndexNumbers.rebase(listOf(100.0, 0.0), 1) }
        refuses { IndexNumbers.rebase(listOf(100.0), 3) }
        assertEquals(50.0, IndexNumbers.deflate(60.0, 120.0), 1e-9)
    }

    @Test
    fun aggregateIndices() {
        val items = listOf(
            IndexNumbers.Price(2.0, 3.0, 10.0, 8.0),
            IndexNumbers.Price(4.0, 5.0, 5.0, 6.0),
        )
        val r = IndexNumbers.aggregates(items)
        // Laspeyres: (3*10 + 5*5) / (2*10 + 4*5) = 55 / 40
        assertEquals(137.5, r.laspeyres, 1e-9)
        // Paasche: (3*8 + 5*6) / (2*8 + 4*6) = 54 / 40
        assertEquals(135.0, r.paasche, 1e-9)
        assertEquals(Math.sqrt(137.5 * 135.0), r.fisher, 1e-9)
        // Marshall-Edgeworth: (3*18 + 5*11) / (2*18 + 4*11) = 109 / 80
        assertEquals(136.25, r.marshallEdgeworth, 1e-9)
        assertEquals(8.0 / 6 * 100, r.dutot, 1e-9)
        assertEquals((1.5 + 1.25) / 2 * 100, r.carli, 1e-9)
        assertEquals(Math.sqrt(1.5 * 1.25) * 100, r.jevons, 1e-9)
        refuses { IndexNumbers.aggregates(listOf(IndexNumbers.Price(0.0, 1.0, 1.0, 1.0))) }
        refuses { IndexNumbers.aggregates(emptyList()) }
    }
}
