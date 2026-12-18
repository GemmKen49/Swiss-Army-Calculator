package com.offline.calculator

import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.Format
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.graph.Relation
import com.offline.calculator.graph.GraphSlider
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.calc.Line
import com.offline.calculator.calc.expandPlusMinus
import com.offline.calculator.calc.MemoryName
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.calc.NotebookLogic
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.convert.Bases
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.solver.Equations
import com.offline.calculator.solver.LinearSystem
import com.offline.calculator.solver.Polynomial
import com.offline.calculator.solver.PolynomialFit
import com.offline.calculator.solver.SolverForm
import com.offline.calculator.solver.SolverKind
import com.offline.calculator.solver.UNKNOWNS
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    private val logic = NotebookLogic(AngleMode.RAD)

    private fun typed(text: String, with: NotebookLogic = logic) =
        text.fold(Notebook()) { state, c -> with.type(state, c).state }

    private fun key(label: String) = (ScientificKeys.numbers + ScientificKeys.functions).flatten().single { it.label == label }

    private fun enter(state: Notebook, text: String, with: NotebookLogic = logic): Notebook {
        val typedLine = text.fold(state) { s, c -> with.type(s, c).state }
        return with.evaluate(typedLine).state
    }

    @Test fun assignmentsStoreMemories() {
        var state = enter(Notebook(), "A=2")
        assertEquals(2.0, state.variables['A'] ?: 0.0, 0.0)
        assertEquals("A = 2", state.lines.last { it.answer != null }.answer?.text())
        state = enter(state, "A=A+1")
        assertEquals(3.0, state.variables['A'] ?: 0.0, 0.0)
        state = enter(state, "B=A×2")
        assertEquals(6.0, state.variables['B'] ?: 0.0, 0.0)
        state = enter(state, "M=1÷4")
        assertEquals(0.25, state.variables['M'] ?: 0.0, 0.0)
        // X stays a solve-for unknown: X²=4 is an equation, not an assignment
        val solved = enter(Notebook(), "X=5")
        assertEquals(5.0, solved.variables['X'] ?: 0.0, 1e-6)
    }

    @Test fun plusMinusGivesBothAnswers() {
        assertEquals(listOf("3+2"), expandPlusMinus("3+2"))
        assertEquals(listOf("3+2", "3−2"), expandPlusMinus("3±2"))
        assertEquals(listOf("+5", "−5"), expandPlusMinus("±5"))
        assertEquals(4, expandPlusMinus("1±2±3").size)
        assertThrows(CalcException::class.java) { expandPlusMinus("1±1±1±1±1") }
        val state = enter(Notebook(), "1±2")
        val answer = state.lines.last { it.answer != null }.answer
        assertEquals("3  or  -1", answer?.text())
        assertEquals(3.0, answer?.value ?: 0.0, 0.0)
        // the same answer twice is shown once
        val single = enter(Notebook(), "4±0")
        assertEquals("4", single.lines.last { it.answer != null }.answer?.text())
        // the quadratic formula in one line: (-3 ± sqrt(9-8)) / 2 -> -1 or -2
        val formula = enter(Notebook(), "(−3±√(9−8))÷2")
        assertEquals(-1.0, formula.lines.last { it.answer != null }.answer?.value ?: 0.0, 1e-12)
    }

    @Test fun movedKeys() {
        val labels = ScientificKeys.functions.flatten().map { it.label }
        assertTrue("Σ" in labels && "CONST" in labels && "e" !in labels && "log▫" !in labels)
        assertEquals("log▫", key("log").shiftLabel)
        assertEquals("CLR", key("DEL").shiftLabel)
        assertEquals("", key("AC").shiftLabel)
        assertEquals("", key("ENG").shiftLabel)
        assertEquals("", key("7").shiftLabel)
        assertTrue(ScientificKeys.constants.any { it.first.startsWith("e ") })
    }

    @Test fun namedMemories() {
        assertEquals("R12", MemoryName.clean(" R 1«2»3"))
        var state = logic.store(Notebook(), "kg", 12.0)
        state = logic.store(state, "A", 3.0)
        assertEquals(mapOf('A' to 3.0), state.variables)
        state = logic.recall(state, "kg").state
        state = logic.type(state, '+').state
        state = logic.recall(state, "A").state
        assertEquals("15", logic.evaluate(state).state.line.answer!!.text())
        val saved = NotebookCodec.decode(NotebookCodec.encode(state))
        assertEquals(mapOf("kg" to 12.0), saved.named)
        assertEquals("15", logic.evaluate(saved).state.line.answer!!.text())
        assertTrue(logic.evaluate(saved.copy(named = emptyMap())).state.line.error!!.contains("kg"))
    }

    @Test fun exponentWheel() {
        assertEquals("123400E-2", NumberFormat.withExponent(1234.0, -2))
        assertEquals("1234", NumberFormat.withExponent(1234.0, 0))
        assertEquals("12.34E2", NumberFormat.withExponent(1234.0, 2))
        val asked = logic.press(typed("1234"), key("ENG"))
        assertEquals(Prompt.Exponent(1234.0, 0), asked.prompt)
        val set = logic.setExponent(asked.state, 1)
        assertEquals(Format.EXPONENT, set.line.answer!!.format)
        assertEquals("123.4E1", set.line.answer!!.text())
    }

    @Test fun equationMode() {
        val solver = NotebookLogic(AngleMode.RAD, solver = true)
        var state = typed("x", solver)
        state = solver.run(state, Cmd.Power("2")).state
        state = solver.type(solver.right(state), '=').state
        state = solver.type(state, '4').state
        assertEquals("x = -2, 2", solver.run(state, Cmd.Equals).state.line.answer!!.label)
    }

    @Test fun polynomials() {
        assertEquals(listOf("2", "3"), Polynomial.roots(listOf(1.0, -5.0, 6.0)).map { it.text() })
        assertEquals(listOf("i", "−i"), Polynomial.roots(listOf(1.0, 0.0, 1.0)).map { it.text() })
        assertEquals(listOf("1", "1", "1"), Polynomial.roots(listOf(1.0, -3.0, 3.0, -1.0)).map { it.text() })
        assertEquals(listOf("1", "1.0005"), Polynomial.roots(listOf(1.0, -2.0005, 1.0005)).map { it.text() })
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6"),
            Polynomial.roots(listOf(1.0, -21.0, 175.0, -735.0, 1624.0, -1764.0, 720.0)).map { it.text() },
        )
        assertEquals(listOf("0", "0", "2"), Polynomial.roots(listOf(1.0, -2.0, 0.0, 0.0)).map { it.text() })
    }

    @Test fun simultaneous() {
        assertEquals(listOf(2.0, 1.0), LinearSystem.solve(listOf(listOf(1.0, 1.0, 3.0), listOf(1.0, -1.0, 1.0))))
        assertEquals(
            "Infinitely many solutions",
            assertThrows(CalcException::class.java) {
                LinearSystem.solve(listOf(listOf(1.0, 1.0, 2.0), listOf(2.0, 2.0, 4.0)))
            }.message,
        )
        assertEquals(
            "No solution",
            assertThrows(CalcException::class.java) {
                LinearSystem.solve(listOf(listOf(1.0, 1.0, 2.0), listOf(1.0, 1.0, 3.0)))
            }.message,
        )
        var form = SolverForm().created(SolverKind.SIMULTANEOUS, 2, 2)
        listOf(listOf("1", "1", "3"), listOf("1", "-1", "1")).forEachIndexed { r, row ->
            row.forEachIndexed { c, text -> form = form.with(r, c, text) }
        }
        assertEquals(listOf("x = 2", "y = 1"), form.solve())
        // Choosing the same shape again keeps the equations; another shape starts afresh.
        assertEquals("1", form.created(SolverKind.SIMULTANEOUS, 2, 2).text(1, 1).replace("-", ""))
        assertEquals(3, form.created(SolverKind.SIMULTANEOUS, 3, 3).rows.size)
        assertEquals("", form.created(SolverKind.SIMULTANEOUS, 3, 3).text(0, 0))
    }

    private fun describe(vararg rows: List<Double>, unknowns: Int) = Equations.describe(rows.toList(), unknowns, UNKNOWNS)

    @Test fun anyNumberOfEquations() {
        // More equations than unknowns that agree.
        assertEquals(
            listOf("x = 2", "y = 1"),
            describe(listOf(1.0, 1.0, 3.0), listOf(1.0, -1.0, 1.0), listOf(2.0, 1.0, 5.0), unknowns = 2),
        )
        // ... or disagree: the closest fit is offered.
        val fit = describe(listOf(1.0, 0.0, 1.0), listOf(0.0, 1.0, 1.0), listOf(1.0, 1.0, 3.0), unknowns = 2)
        assertEquals("No exact solution. Closest fit:", fit[0])
        assertEquals(listOf("x = 1.333333333", "y = 1.333333333"), fit.drop(1))
        // Fewer equations than unknowns: all the solutions.
        assertEquals(
            listOf("Infinitely many solutions", "x = 3 − y", "y = any value"),
            describe(listOf(1.0, 1.0, 3.0), unknowns = 2),
        )
        assertEquals(
            listOf("Infinitely many solutions", "x = 1 − 2z", "y = 3 + z", "z = any value"),
            describe(listOf(1.0, 0.0, 2.0, 1.0), listOf(0.0, 1.0, -1.0, 3.0), unknowns = 3),
        )
        // The same equation twice is not a contradiction.
        assertEquals(listOf("x = 2"), describe(listOf(1.0, 2.0), listOf(2.0, 4.0), unknowns = 1))
        assertEquals(
            "No solution",
            assertThrows(CalcException::class.java) { describe(listOf(1.0, 1.0, 2.0), listOf(1.0, 1.0, 3.0), unknowns = 2) }.message,
        )
        assertEquals(
            "Add an equation",
            assertThrows(CalcException::class.java) { Equations.describe(emptyList(), 2, UNKNOWNS) }.message,
        )
    }

    @Test fun manyUnknowns() {
        // x_i = i; each equation has a 2 on its own unknown and 1 on the others.
        val n = 10
        var form = SolverForm().created(SolverKind.SIMULTANEOUS, 2, n)
        for (row in 0 until n) {
            var total = 0
            for (col in 0 until n) {
                val coefficient = if (row == col) 2 else 1
                total += coefficient * (col + 1)
                form = form.with(row, col, "$coefficient")
            }
            form = form.with(row, n, "$total")
        }
        assertEquals(List(n) { "${UNKNOWNS[it]} = ${it + 1}" }, form.solve())
        form = form.addRow().removeRow(0)
        assertEquals(n, form.rows.size)
        assertEquals(1, SolverForm().removeRow(0).rows.size)
    }

    @Test fun highDegrees() {
        val roots = (1..10).toList()
        // Coefficients of (x-1)(x-2)…(x-10), highest power first.
        var c = listOf(1L)
        for (r in roots) c = (c + 0L).zip(listOf(0L) + c.map { it * -r }) { a, b -> a + b }
        var form = SolverForm().created(SolverKind.POLYNOMIAL, 10, 2)
        c.forEachIndexed { i, v -> form = form.with(0, i, "$v") }
        val found = form.solve().map { it.substringAfter("= ").substringBefore(" ").toDouble() }.sorted()
        found.forEachIndexed { i, v -> assertEquals(roots[i].toDouble(), v, 1e-4) }
    }

    @Test fun severalPolynomials() {
        var form = SolverForm().created(SolverKind.POLYNOMIAL, 2, 2).addRow()
        listOf("1", "-3", "2").forEachIndexed { c, t -> form = form.with(0, c, t) }
        listOf("1", "0", "1").forEachIndexed { c, t -> form = form.with(1, c, t) }
        assertEquals(
            listOf("Equation 1", "x1 = 1", "x2 = 2", "Equation 2", "x1 = i", "x2 = −i"),
            form.solve(),
        )
    }

    @Test fun polynomialsAreRecognised() {
        fun fit(f: (Double) -> Double) = PolynomialFit.of(f)
        assertEquals(listOf(1.0, -4.0, 4.0), fit { it * it - 4 * it + 4 })
        assertEquals(listOf(5.0), fit { 5.0 })
        assertEquals(listOf(0.0), fit { 0.0 })
        assertEquals(listOf(1.0, 0.0, -1000000.0, 0.0, 1.0), fit { it.pow(4) - 1e6 * it * it + 1 })
        assertEquals(listOf(0.5, 0.0, -2.5, 0.0), fit { 0.5 * it * it * it - 2.5 * it })
        assertEquals(null, fit { cos(it) - it })
        assertEquals(null, fit { sqrt(it) - 2 })
        assertEquals(null, fit { sin(PI * it) })
        assertEquals(null, fit { abs(it) })
    }

    @Test fun anyEquationFindsWhatPolynomialsFind() {
        val solver = NotebookLogic(AngleMode.RAD, solver = true)
        fun solve(text: String): String {
            val state = typed(text, solver)
            val done = solver.run(state, Cmd.Equals).state.line
            return done.answer?.let { it.label ?: it.text() } ?: "error: ${done.error}"
        }
        // A repeated root, a huge root and no real roots used to give "No solution found".
        assertEquals("x = 2", solve("x×x−4×x+4=0"))
        assertEquals(true, solve("x×x−1000000×x+1=0").let { it.startsWith("x = ") && it.endsWith("1000000") })
        assertEquals("error: No real solution. Complex: x = i, −i", solve("x×x+1=0"))
        // Plain sums are just calculated.
        assertEquals("5", solve("2+3"))
        assertEquals("x = 0.7390851332", solve("cos(x)=x"))
    }

    @Test fun numberBases() {
        fun value(text: String, base: Int) = Bases.evaluate(text, base)
        assertEquals("FF", Bases.format(value("255", 10), 16))
        assertEquals(BigInteger.valueOf(5), value("12", 3))
        assertEquals(BigInteger.valueOf(8), value("1100&1010", 2))
        assertEquals(BigInteger.valueOf(14), value("1100|1010", 2))
        assertEquals(BigInteger.valueOf(6), value("1100⊕1010", 2))
        assertEquals(BigInteger.valueOf(-6), value("~5", 10))
        assertEquals(BigInteger.valueOf(40), value("5≪3", 10))
        assertEquals(BigInteger.valueOf(17), value("2+3×5", 10))
        assertEquals(BigInteger.valueOf(35), value("z", 36))
        assertThrows(CalcException::class.java) { value("2", 2) }
        assertThrows(CalcException::class.java) { value("1≪999999", 10) }
    }

    @Test fun slidersAndRelations() {
        val slider = GraphSlider('a', -1.0, 1.0, 0.1, 0.0)
        assertEquals(0.3, slider.at(0.31).value, 0.0)
        assertEquals(1.0, slider.at(5.0).value, 0.0)
        assertTrue(GraphSlider('α').valid && GraphSlider(';').valid)
        assertTrue(!GraphSlider('x').valid && !GraphSlider('2').valid && !GraphSlider('a', 1.0, 1.0).valid)

        val context = EvalContext(x = 2.0, named = mapOf("a" to 3.0, "s" to 10.0))
        fun value(text: String) = ExpressionParser.parse(text, setOf('a', 's')).eval(context)
        assertEquals(12.0, value("ax^(2)"), 0.0)
        assertEquals(6.0, value("xa"), 0.0)
        assertEquals(10.0 * kotlin.math.sin(2.0), value("ssin(x)"), 1e-12)
        assertEquals(3.0, value("abs(−a)"), 0.0)

        val functions = Notebook(listOf(Line(Editor(MathCodec.fromText("ax")), tag = Relation.AT_MOST.name)))
        val book = GraphBook().update(1) { it.copy(sliders = listOf(slider), functions = functions) }
        val opened = GraphCodec.decode(GraphCodec.encode(book))!!.tab
        assertEquals(listOf(slider), opened.sliders)
        // A relation saved by an older version becomes a symbol in front of the function.
        assertEquals("≤ax", com.offline.calculator.mathedit.Linearizer.code(opened.functions.line.editor.nodes))
        assertEquals(Relation.EQUAL, com.offline.calculator.graph.LineStyle.of(opened.functions.line.tag).legacy)
    }

    @Test fun graphExtras() {
        val low = GraphMath.extrema(-10.0, 10.0, maximum = false) { (it - 1) * (it - 1) - 4 }.single()
        assertEquals(1.0, low.x, 1e-6)
        assertEquals(-4.0, low.y, 1e-9)
        assertTrue(GraphMath.extrema(-10.0, 10.0, maximum = true) { 1 / (it * it) }.isEmpty())
    }
}
