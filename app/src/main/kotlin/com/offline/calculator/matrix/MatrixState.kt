package com.offline.calculator.matrix

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser

/** The largest number of rows or columns. */
const val MATRIX_MAX = 6

/** How many matrices can exist at once. */
const val MATRIX_LIMIT = 10

/** Names are capital letters, except E (it would read as an exponent) and M (the last answer). */
fun isMatrixName(c: Char) = c in 'A'..'Z' && c != 'E' && c != 'M'

/** The boxes of one matrix. All of them are kept, so shrinking and growing loses nothing. */
data class MatrixGrid(
    val name: Char = 'A',
    val rows: Int = 2,
    val cols: Int = 2,
    val cells: List<String> = List(MATRIX_MAX * MATRIX_MAX) { "" },
) {
    fun text(row: Int, col: Int) = cells[row * MATRIX_MAX + col]

    fun with(row: Int, col: Int, text: String) =
        copy(cells = cells.toMutableList().also { it[row * MATRIX_MAX + col] = text })

    /** An empty box counts as 0; each box may hold a calculation such as 1÷3. */
    fun matrix(label: String = name.toString()) = Matrix(
        rows, cols,
        List(rows * cols) {
            val entry = text(it / cols, it % cols)
            if (entry.isBlank()) 0.0 else try {
                ExpressionParser.evaluate(entry)
            } catch (e: CalcException) {
                throw CalcException("Check matrix $label, row ${it / cols + 1}, column ${it % cols + 1}")
            }
        },
    )

    companion object {
        fun of(matrix: Matrix, name: Char, text: (Double) -> String): MatrixGrid {
            var grid = MatrixGrid(name, matrix.rows, matrix.cols)
            for (r in 0 until matrix.rows) for (c in 0 until matrix.cols) grid = grid.with(r, c, text(matrix[r, c]))
            return grid
        }
    }
}

/** The matrices and the calculation being typed. */
data class MatrixState(
    val grids: List<MatrixGrid> = listOf(MatrixGrid('A'), MatrixGrid('B'), MatrixGrid('C')),
    val selected: Int = 0,
    val expression: String = "",
) {
    val grid get() = grids[selected]

    /** The name is kept; only the numbers and size are replaced. */
    fun withGrid(next: MatrixGrid, index: Int = selected) =
        copy(grids = grids.toMutableList().also { it[index] = next.copy(name = grids[index].name) })

    /** The first name no matrix uses, or null when they are all taken. */
    private fun freeName(): Char? = ('A'..'Z').firstOrNull { isMatrixName(it) && grids.none { g -> g.name == it } }

    fun add(): MatrixState {
        val name = freeName()
        return if (name == null || grids.size >= MATRIX_LIMIT) this else copy(grids = grids + MatrixGrid(name), selected = grids.size)
    }

    fun remove(index: Int): MatrixState {
        if (grids.size <= 1 || index !in grids.indices) return this
        val rest = grids.filterIndexed { i, _ -> i != index }
        val next = if (index < selected) selected - 1 else selected
        return copy(grids = rest, selected = next.coerceIn(0, rest.lastIndex))
    }

    /** Why [name] cannot be used for matrix [index], or null if it can. */
    fun nameProblem(index: Int, name: Char): String? = when {
        name == 'E' || name == 'M' -> "$name is kept: E is a power of ten and M is the last answer."
        !isMatrixName(name) -> "Use a capital letter."
        grids.indices.any { it != index && grids[it].name == name } -> "$name is already used by another matrix."
        else -> null
    }

    /** Renames matrix [index], also in the calculation. Does nothing if the name cannot be used. */
    fun rename(index: Int, name: Char): MatrixState {
        if (index !in grids.indices || nameProblem(index, name) != null) return this
        val old = grids[index].name
        // "Ans" and "det" are words, not matrices called A and d.
        val text = Regex("(?<![A-Za-z])$old(?![a-z])").replace(expression, name.toString())
        return copy(grids = grids.mapIndexed { i, g -> if (i == index) g.copy(name = name) else g }, expression = text)
    }

    /** [last] is the previous matrix answer, used for Ans. */
    fun evaluate(last: Matrix?): MatrixValue = MatrixMath.evaluate(expression, grid.name) { name ->
        if (name == 'M') last ?: throw CalcException("There is no matrix answer yet")
        else (grids.firstOrNull { it.name == name } ?: throw CalcException("There is no matrix $name")).matrix(name.toString())
    }

    companion object {
        private const val GRID = '\u0011'
        private const val CELL = '\u0012'
        /** Earlier versions kept three matrices of at most 4 × 4. */
        private const val OLD_MAX = 4

        fun encode(state: MatrixState): String = (
            state.grids.map { (listOf("${it.name}", "${it.rows}", "${it.cols}") + it.cells).joinToString("$CELL") } +
                listOf("${state.selected}", state.expression)
            ).joinToString("$GRID")

        fun decode(text: String): MatrixState {
            val parts = text.split(GRID)
            if (parts.size == 5 && parts.take(3).all { it.split(CELL).size == 2 + OLD_MAX * OLD_MAX }) return legacy(parts)
            if (parts.size < 3) return MatrixState()
            val grids = parts.dropLast(2).map { part ->
                val f = part.split(CELL)
                val name = f[0].singleOrNull()?.takeIf(::isMatrixName)
                if (name == null || f.size != 3 + MATRIX_MAX * MATRIX_MAX) return MatrixState()
                MatrixGrid(
                    name,
                    f[1].toIntOrNull()?.coerceIn(1, MATRIX_MAX) ?: 2,
                    f[2].toIntOrNull()?.coerceIn(1, MATRIX_MAX) ?: 2,
                    f.drop(3),
                )
            }
            if (grids.size > MATRIX_LIMIT || grids.map { it.name }.toSet().size != grids.size) return MatrixState()
            return MatrixState(grids, parts[parts.size - 2].toIntOrNull()?.coerceIn(0, grids.lastIndex) ?: 0, parts.last())
        }

        private fun legacy(parts: List<String>): MatrixState {
            val grids = parts.take(3).mapIndexed { i, part ->
                val f = part.split(CELL)
                val cells = MutableList(MATRIX_MAX * MATRIX_MAX) { "" }
                for (r in 0 until OLD_MAX) for (c in 0 until OLD_MAX) cells[r * MATRIX_MAX + c] = f[2 + r * OLD_MAX + c]
                MatrixGrid(
                    "ABC"[i],
                    f[0].toIntOrNull()?.coerceIn(1, OLD_MAX) ?: 2,
                    f[1].toIntOrNull()?.coerceIn(1, OLD_MAX) ?: 2,
                    cells,
                )
            }
            return MatrixState(grids, parts[3].toIntOrNull()?.coerceIn(0, 2) ?: 0, parts[4])
        }
    }
}
