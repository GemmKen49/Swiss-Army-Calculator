package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.matrix.Matrix
import com.offline.calculator.matrix.MATRIX_LIMIT
import com.offline.calculator.matrix.MatrixGrid
import com.offline.calculator.matrix.MatrixMath
import com.offline.calculator.matrix.MatrixState
import com.offline.calculator.matrix.MatrixValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MatrixTest {
    private val a = Matrix(2, 2, listOf(1.0, 2.0, 3.0, 4.0))
    private val b = Matrix(2, 1, listOf(5.0, 6.0))

    private fun value(text: String) = MatrixMath.evaluate(text) {
        when (it) {
            'A' -> a
            'B' -> b
            else -> throw CalcException("There is no matrix $it")
        }
    }

    private fun grid(text: String) = (value(text) as MatrixValue.Grid).matrix.values

    @Test fun calculations() {
        assertEquals(listOf(2.0, 4.0, 6.0, 8.0), grid("A+A"))
        assertEquals(listOf(2.0, 4.0, 6.0, 8.0), grid("2A"))
        assertEquals(listOf(17.0, 39.0), grid("A×B"))
        assertEquals(listOf(7.0, 10.0, 15.0, 22.0), grid("A^2"))
        assertEquals(listOf(-2.0, 1.0, 1.5, -0.5), grid("A⁻¹"))
        assertEquals(listOf(1.0, 0.0, 0.0, 1.0), grid("A×A⁻¹"))
        assertEquals(listOf(1.0, 3.0, 2.0, 4.0), grid("Aᵀ"))
        assertEquals(MatrixValue.Number(-2.0), value("det(A)"))
        assertEquals(MatrixValue.Number(-6.0), value("3det(A"))
    }

    @Test fun mistakes() {
        for (text in listOf("B×A", "A+B", "B⁻¹", "det(B)", "A+1", "1÷A", "A×", "D", "A^0.5")) {
            assertThrows(text, CalcException::class.java) { value(text) }
        }
        val singular = Matrix(2, 2, listOf(1.0, 2.0, 2.0, 4.0))
        assertThrows(CalcException::class.java) { singular.inverse() }
        assertEquals(0.0, singular.determinant(), 0.0)
    }

    @Test fun state() {
        var grid = MatrixGrid().with(0, 0, "1÷2").with(1, 1, "4")
        assertEquals(listOf(0.5, 0.0, 0.0, 4.0), grid.matrix("A").values)
        grid = grid.copy(rows = 1, cols = 1).copy(rows = 2, cols = 2)
        assertEquals("4", grid.text(1, 1))
        val state = MatrixState(expression = "A×B").withGrid(grid, 1)
        assertEquals('B', state.grids[1].name)
        assertEquals(state, MatrixState.decode(MatrixState.encode(state)))
        assertEquals(MatrixState(), MatrixState.decode(""))
    }

    @Test fun manyMatrices() {
        var state = MatrixState(expression = "Ans+A×B")
        state = state.add()
        assertEquals(listOf('A', 'B', 'C', 'D'), state.grids.map { it.name })
        assertEquals(3, state.selected)
        // E and M are kept, so the next free name after D is F.
        assertEquals('F', state.add().grids.last().name)
        repeat(20) { state = state.add() }
        assertEquals(MATRIX_LIMIT, state.grids.size)
        state = state.copy(selected = 0)
        assertEquals("A is already used by another matrix.".replace("A", "B"), state.nameProblem(0, 'B'))
        assertEquals(null, state.nameProblem(0, 'A'))
        assertEquals(null, state.nameProblem(0, 'Z'))
        assertEquals(true, state.nameProblem(0, 'M') != null && state.nameProblem(0, 'E') != null && state.nameProblem(0, 'a') != null)
        // Renaming follows into the calculation but leaves "Ans" alone.
        val renamed = state.rename(0, 'Z')
        assertEquals("Ans+Z×B", renamed.expression)
        assertEquals(renamed, MatrixState.decode(MatrixState.encode(renamed)))
        assertEquals(state, state.rename(0, 'B'))
        val smaller = renamed.copy(selected = 3).remove(0)
        assertEquals(2, smaller.selected)
        assertEquals(MATRIX_LIMIT - 1, smaller.grids.size)
        assertEquals(1, MatrixState(grids = listOf(MatrixGrid())).remove(0).grids.size)
    }

    @Test fun lookupAndSize() {
        val state = MatrixState(expression = "A×Z").add().add().add()
        assertEquals("There is no matrix Z", assertThrows(CalcException::class.java) { state.evaluate(null) }.message)
        var grid = MatrixGrid('A', 6, 6)
        for (i in 0 until 6) grid = grid.with(i, i, "1")
        val identity = MatrixState(listOf(grid), expression = "A×A").evaluate(null) as MatrixValue.Grid
        assertEquals(6, identity.matrix.rows)
        assertEquals(1.0, identity.matrix[5, 5], 0.0)
        assertEquals(MatrixValue.Number(1.0), MatrixState(listOf(grid), expression = "det(A)").evaluate(null))
    }

    @Test fun oldSavedMatricesAreKept() {
        val cell = '\u0012'
        val grid = '\u0011'
        fun old(vararg first: String) = (listOf("2", "2") + first.toList() + List(16 - first.size) { "" }).joinToString("$cell")
        val text = listOf(old("1", "2", "", "", "3", "4"), old(), old("9"), "2", "A+C").joinToString("$grid")
        val state = MatrixState.decode(text)
        assertEquals(listOf('A', 'B', 'C'), state.grids.map { it.name })
        assertEquals(listOf("1", "2", "3", "4"), listOf(state.grids[0].text(0, 0), state.grids[0].text(0, 1), state.grids[0].text(1, 0), state.grids[0].text(1, 1)))
        assertEquals("9", state.grids[2].text(0, 0))
        assertEquals(2, state.selected)
        assertEquals("A+C", state.expression)
    }

    @Test
    fun bareOperationsUseTheCurrentMatrix() {
        val a = Matrix(2, 2, listOf(1.0, 2.0, 3.0, 4.0))
        val b = Matrix(2, 2, listOf(2.0, 0.0, 0.0, 2.0))
        val names = { c: Char -> if (c == 'A') a else if (c == 'B') b else throw CalcException("no $c") }
        fun grid(text: String, current: Char) = (MatrixMath.evaluate(text, current, names) as MatrixValue.Grid).matrix
        fun number(text: String, current: Char) = (MatrixMath.evaluate(text, current, names) as MatrixValue.Number).value
        assertEquals(a.inverse().tidied(), grid("⁻¹", 'A'))
        assertEquals(b.inverse().tidied(), grid("⁻¹", 'B'))
        assertEquals(a.transpose(), grid("ᵀ", 'A'))
        assertEquals(a * a, grid("^2", 'A'))
        assertEquals(-2.0, number("det()", 'A'), 1e-9)
        assertEquals(-2.0, number("det", 'A'), 1e-9)
        assertEquals(4.0, number("det(", 'B'), 1e-9)
        assertEquals(a * b.inverse().tidied(), grid("A×B⁻¹", 'A'))
        assertEquals(a * a.inverse().tidied(), grid("A×⁻¹", 'A'))
        assertEquals(-2.0, number("2×det", 'A') / 2, 1e-9)
        try {
            MatrixMath.evaluate("⁻¹", null, names)
            org.junit.Assert.fail()
        } catch (e: CalcException) {
            assertTrue(e.message!!.contains("Pick a matrix"))
        }
    }
}
