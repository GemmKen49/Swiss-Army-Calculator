package com.offline.calculator.matrix

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser

const val MATRIX_MAX = 4

/** The boxes of one matrix. All 16 are kept, so shrinking and growing loses nothing. */
data class MatrixGrid(
    val rows: Int = 2,
    val cols: Int = 2,
    val cells: List<String> = List(MATRIX_MAX * MATRIX_MAX) { "" },
) {
    fun text(row: Int, col: Int) = cells[row * MATRIX_MAX + col]

    fun with(row: Int, col: Int, text: String) =
        copy(cells = cells.toMutableList().also { it[row * MATRIX_MAX + col] = text })

    /** An empty box counts as 0; each box may hold a calculation such as 1÷3. */
    fun matrix(name: String) = Matrix(
        rows, cols,
        List(rows * cols) {
            val entry = text(it / cols, it % cols)
            if (entry.isBlank()) 0.0 else try {
                ExpressionParser.evaluate(entry)
            } catch (e: CalcException) {
                throw CalcException("Check matrix $name, row ${it / cols + 1}, column ${it % cols + 1}")
            }
        },
    )

    companion object {
        fun of(matrix: Matrix, text: (Double) -> String): MatrixGrid {
            var grid = MatrixGrid(matrix.rows, matrix.cols)
            for (r in 0 until matrix.rows) for (c in 0 until matrix.cols) grid = grid.with(r, c, text(matrix[r, c]))
            return grid
        }
    }
}

/** Matrices A, B and C and the calculation being typed. */
data class MatrixState(
    val grids: List<MatrixGrid> = List(3) { MatrixGrid() },
    val selected: Int = 0,
    val expression: String = "",
) {
    val grid get() = grids[selected]

    fun withGrid(next: MatrixGrid, index: Int = selected) =
        copy(grids = grids.toMutableList().also { it[index] = next })

    /** [last] is the previous matrix answer, used for Ans. */
    fun evaluate(last: Matrix?): MatrixValue = MatrixMath.evaluate(expression) { name ->
        if (name == 'M') last ?: throw CalcException("There is no matrix answer yet")
        else grids["ABC".indexOf(name)].matrix(name.toString())
    }

    companion object {
        private const val GRID = '\u0011'
        private const val CELL = '\u0012'

        fun encode(state: MatrixState): String = (
            state.grids.map { (listOf("${it.rows}", "${it.cols}") + it.cells).joinToString("$CELL") } +
                listOf("${state.selected}", state.expression)
            ).joinToString("$GRID")

        fun decode(text: String): MatrixState {
            val parts = text.split(GRID)
            if (parts.size != 5) return MatrixState()
            val grids = parts.take(3).map { part ->
                val f = part.split(CELL)
                if (f.size != 2 + MATRIX_MAX * MATRIX_MAX) return MatrixState()
                val rows = f[0].toIntOrNull()?.coerceIn(1, MATRIX_MAX) ?: 2
                val cols = f[1].toIntOrNull()?.coerceIn(1, MATRIX_MAX) ?: 2
                MatrixGrid(rows, cols, f.drop(2))
            }
            return MatrixState(grids, parts[3].toIntOrNull()?.coerceIn(0, 2) ?: 0, parts[4])
        }
    }
}
