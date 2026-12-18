package com.offline.calculator.calc

import com.offline.calculator.mathedit.BoxKind
import com.offline.calculator.mathedit.Node

enum class MenuKind { CONSTANTS, CONVERSIONS, ANGLES, CLEAR, MODE, RELATIONS }

/** What the Calculate tab does; the Mode button at its top right chooses. */
enum class CalcMode(val label: String) {
    DEFAULT("Calculator"), EQUATION("Equation solver"), MATRIX("Matrices"), STATISTICS("Statistics"), VENN("Venn diagram"), TRIG("Trigonometry"),
    SEQUENCE("Sequences and series"), LOGEXP("Logs and exponents"),
    VECTORS("Vectors"), INDEX("Price index numbers"), FUNCTIONS("Functions"),
}

/** Everything a key can do. */
sealed interface Cmd {
    data class Type(val token: Node.Token, val operator: Boolean = false) : Cmd
    data class Template(val kind: BoxKind) : Cmd
    data class Power(val exponent: String? = null) : Cmd
    data object TenPower : Cmd
    data object EPower : Cmd
    data class Trig(val name: String, val inverse: Boolean) : Cmd
    data object Hyp : Cmd
    data object Equals : Cmd
    data object Delete : Cmd
    data object Clear : Cmd
    data object Solve : Cmd
    data object Calc : Cmd
    data object Store : Cmd
    data object Recall : Cmd
    data class MemoryAdd(val sign: Int) : Cmd
    data object Dms : Cmd
    data object Eng : Cmd
    data class Menu(val kind: MenuKind) : Cmd
}

enum class Tone { NUMBER, FUNCTION, ACTION, EQUALS }

data class SciKey(
    val label: String,
    val primary: Cmd,
    val shiftLabel: String = "",
    val shift: Cmd? = null,
    val tone: Tone = Tone.FUNCTION,
)

/** EDIT THESE ROWS to move, add or remove calculator keys. */
object ScientificKeys {
    private fun type(show: String, code: String = show) = Cmd.Type(Node.Token(show, code))
    private fun operator(show: String, code: String = show) = Cmd.Type(Node.Token(show, code), operator = true)
    private fun number(digit: String, shiftLabel: String = "", shift: Cmd? = null) =
        SciKey(digit, type(digit), shiftLabel, shift, Tone.NUMBER)

    /** Layout 1: the number pad. */
    val numbers: List<List<SciKey>> = listOf(
        listOf(
            number("7"), number("8"), number("9"),
            SciKey("DEL", Cmd.Delete, "CLR", Cmd.Menu(MenuKind.CLEAR), Tone.ACTION),
            SciKey("AC", Cmd.Clear, tone = Tone.ACTION),
        ),
        listOf(
            number("4"), number("5"), number("6"),
            SciKey("×", operator("×"), "nPr", operator("P", " nPr "), tone = Tone.NUMBER),
            SciKey("÷", operator("÷"), "nCr", operator("C", " nCr "), tone = Tone.NUMBER),
        ),
        listOf(
            number("1"), number("2"), number("3"),
            SciKey("+", operator("+"), "Pol", type("Pol(", "pol("), tone = Tone.NUMBER),
            SciKey("−", operator("−"), "Rec", type("Rec(", "rec("), tone = Tone.NUMBER),
        ),
        listOf(
            number("0", "Rnd", type("Rnd(", "rnd(")),
            number("."),
            SciKey("×10ˣ", Cmd.TenPower, "π", type("π"), Tone.NUMBER),
            SciKey("Ans", type("Ans", "ans"), "DRG▸", Cmd.Menu(MenuKind.ANGLES), tone = Tone.NUMBER),
            SciKey("=", Cmd.Equals, tone = Tone.EQUALS),
        ),
    )

    /** Layout 2: the function keys. Letters are on the ALPHA keyboard. */
    val functions: List<List<SciKey>> = listOf(
        listOf(
            SciKey("CALC", Cmd.Calc, "SOLVE", Cmd.Solve),
            SciKey("∫", Cmd.Template(BoxKind.INTEGRAL), "d/dx", Cmd.Template(BoxKind.DERIVATIVE)),
            SciKey("x⁻¹", Cmd.Power("−1"), "x!", operator("!")),
            SciKey("CONST", Cmd.Menu(MenuKind.CONSTANTS), "CONV", Cmd.Menu(MenuKind.CONVERSIONS)),
        ),
        listOf(
            SciKey("▫/▫", Cmd.Template(BoxKind.FRACTION), "▫▫/▫", Cmd.Template(BoxKind.MIXED)),
            SciKey("√", Cmd.Template(BoxKind.SQRT), "∛", type("∛(", "cbrt(")),
            SciKey("x²", Cmd.Power("2"), "x³", Cmd.Power("3")),
            SciKey("xʸ", Cmd.Power(), "ʸ√", Cmd.Template(BoxKind.ROOT)),
            SciKey("log", type("log("), "log▫", Cmd.Template(BoxKind.LOGBASE)),
            SciKey("ln", type("ln("), "eˣ", Cmd.EPower),
        ),
        listOf(
            SciKey("Σ", Cmd.Template(BoxKind.SUM), "±", type("±")),
            SciKey("°′″", Cmd.Dms),
            SciKey("hyp", Cmd.Hyp, "Abs", Cmd.Template(BoxKind.ABS)),
            SciKey("sin", Cmd.Trig("sin", false), "sin⁻¹", Cmd.Trig("sin", true)),
            SciKey("cos", Cmd.Trig("cos", false), "cos⁻¹", Cmd.Trig("cos", true)),
            SciKey("tan", Cmd.Trig("tan", false), "tan⁻¹", Cmd.Trig("tan", true)),
        ),
        listOf(
            SciKey("RCL", Cmd.Recall, "STO", Cmd.Store),
            SciKey("ENG", Cmd.Eng),
            SciKey("(", type("("), "%", operator("%")),
            SciKey(")", type(")"), ",", type(",")),
            SciKey("Ran#", type("Ran#", "ran#"), "RanInt", type("RanInt(", "ranint(")),
            SciKey("M+", Cmd.MemoryAdd(1), "M−", Cmd.MemoryAdd(-1)),
        ),
    )

    /** The number pad with brackets instead of Ans and "=", and no SHIFT labels. */
    val converter: List<List<SciKey>> = numbers.map { row ->
        row.map { key ->
            when (key.label) {
                "Ans" -> SciKey("(", type("("), tone = Tone.NUMBER)
                "=" -> SciKey(")", type(")"), tone = Tone.NUMBER)
                else -> key.copy(shiftLabel = "", shift = null)
            }
        }
    }

    /** The matrix screen's number pad: Ans and "=" stay, and there are no SHIFT labels. */
    val matrix: List<List<SciKey>> = numbers.map { row -> row.map { it.copy(shiftLabel = "", shift = null) } }

    /** For typing a list of numbers: a comma and "=" where the converter has brackets. */
    val statistics: List<List<SciKey>> = converter.map { row ->
        row.map { key ->
            when (key.label) {
                "(" -> SciKey(",", type(","), tone = Tone.NUMBER)
                ")" -> SciKey("=", Cmd.Equals, tone = Tone.EQUALS)
                else -> key
            }
        }
    }

    /**
     * The number pad for graphs: Ans becomes the graph variable, and "=" types an equals sign
     * (SHIFT offers < > ≤ ≥) instead of calculating.
     */
    private fun graphNumbers(variable: String) = numbers.map { row ->
        row.map { key ->
            when (key.label) {
                "Ans" -> SciKey(variable, type(variable, "x"), "DRG▸", Cmd.Menu(MenuKind.ANGLES), Tone.NUMBER)
                "=" -> SciKey("=", type("="), "< > ≤ ≥", Cmd.Menu(MenuKind.RELATIONS), Tone.EQUALS)
                else -> key
            }
        }
    }

    val graph = graphNumbers("x")
    val polar = graphNumbers("θ")

    /** The ALPHA keyboard. A–F, X, Y and M are memories. */
    val letters = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    const val SYMBOLS = "=,()"

    private fun constant(name: String, value: String) = name to (type(name, "($value)") as Cmd)
    private fun conversion(name: String, code: String) = name to (type(name, code) as Cmd)

    val constants: List<Pair<String, Cmd>> = listOf(
        constant("c", "299792458"), constant("g", "9.80665"), constant("G", "6.6743E-11"),
        constant("h", "6.62607015E-34"), constant("ħ", "1.054571817E-34"), constant("qe", "1.602176634E-19"),
        constant("me", "9.1093837139E-31"), constant("mp", "1.67262192595E-27"),
        constant("mn", "1.67492750056E-27"), constant("u", "1.66053906892E-27"),
        constant("NA", "6.02214076E23"), constant("k", "1.380649E-23"), constant("R", "8.314462618"),
        constant("F", "96485.33212"), constant("σ", "5.670374419E-8"), constant("ε0", "8.8541878188E-12"),
        constant("µ0", "1.25663706127E-6"), constant("atm", "101325"),
        "e (Euler's number)" to type("e"),
    )

    val conversions: List<Pair<String, Cmd>> = listOf(
        conversion("in▸cm", "×2.54"), conversion("cm▸in", "÷2.54"),
        conversion("ft▸m", "×0.3048"), conversion("m▸ft", "÷0.3048"),
        conversion("yd▸m", "×0.9144"), conversion("m▸yd", "÷0.9144"),
        conversion("mile▸km", "×1.609344"), conversion("km▸mile", "÷1.609344"),
        conversion("acre▸m²", "×4046.8564224"), conversion("m²▸acre", "÷4046.8564224"),
        conversion("gal(US)▸L", "×3.785411784"), conversion("L▸gal(US)", "÷3.785411784"),
        conversion("oz▸g", "×28.349523125"), conversion("g▸oz", "÷28.349523125"),
        conversion("lb▸kg", "×0.45359237"), conversion("kg▸lb", "÷0.45359237"),
        conversion("km/h▸m/s", "÷3.6"), conversion("m/s▸km/h", "×3.6"),
        conversion("hp▸kW", "×0.7456998715822702"), conversion("kW▸hp", "÷0.7456998715822702"),
        conversion("cal▸J", "×4.184"), conversion("J▸cal", "÷4.184"),
    )

    /** Offered by SHIFT + "=" on the graph keypad. */
    val relations: List<Pair<String, Cmd>> = listOf(
        "<   less than" to type("<"),
        ">   greater than" to type(">"),
        "≤   less than or equal to" to type("≤"),
        "≥   greater than or equal to" to type("≥"),
    )

    val angles: List<Pair<String, Cmd>> = listOf(
        "Value is in degrees" to type("deg▸(", "deg("),
        "Value is in radians" to type("rad▸(", "rad("),
        "Value is in gradians" to type("gra▸(", "gra("),
    )
}
