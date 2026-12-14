package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.matrix.Matrix
import com.offline.calculator.matrix.MatrixGrid
import com.offline.calculator.matrix.MatrixMath
import com.offline.calculator.matrix.MatrixState
import com.offline.calculator.matrix.MatrixValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MatrixTest {
    private val a = Matrix(2, 2, listOf(1.0, 2.0, 3.0, 4.0))
    private val b = Matrix(2, 1, listOf(5.0, 6.0))

    private fun value(text: String) = MatrixMath.evaluate(text) { if (it == 'B') b else a }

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
        assertEquals(state, MatrixState.decode(MatrixState.encode(state)))
        assertEquals(MatrixState(), MatrixState.decode(""))
    }
}
