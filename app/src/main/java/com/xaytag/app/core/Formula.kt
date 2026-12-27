package com.xaytag.app.core

import java.math.BigDecimal

/** Eine Gleichung wie "U = R × I". */
class Equation(val left: Node, val right: Node) {
    /** In der Reihenfolge, in der sie vorkommen. */
    val names: List<String> = (left.names() + right.names()).distinct()
    fun text() = "${left.text()} = ${right.text()}"

    /** Stellt nach [name] um. Null, wenn die Größe mehrmals vorkommt. */
    fun solve(name: String): Node? {
        val l = left.names().count { it == name }; val r = right.names().count { it == name }
        if (l + r != 1) return null
        return if (l == 1) undo(left, name, right) else undo(right, name, left)
    }

    private fun undo(n: Node, name: String, y: Node): Node? {
        fun inside(x: Node) = name in x.names()
        return when (n) {
            is Var -> y
            is Num, is Fact -> null
            is Neg -> undo(n.a, name, Neg(y))
            is Pct -> undo(n.a, name, Op('*', y, Num(BigDecimal(100))))
            is Op -> if (inside(n.a)) undo(n.a, name, when (n.op) {
                '+' -> Op('-', y, n.b); '-' -> Op('+', y, n.b); '*' -> Op('/', y, n.b); '/' -> Op('*', y, n.b)
                else -> if (n.b == Num(BigDecimal(2))) Fn("sqrt", y) else Op('^', y, Op('/', ONE, n.b))
            }) else undo(n.b, name, when (n.op) {
                '+' -> Op('-', y, n.a); '-' -> Op('-', n.a, y); '*' -> Op('/', y, n.a); '/' -> Op('/', n.a, y)
                else -> Op('/', Fn("ln", y), Fn("ln", n.a))
            })
            is Fn -> undo(n.a, name, when (n.name) {
                "sqrt" -> Op('^', y, Num(BigDecimal(2))); "sin" -> Fn("asin", y); "cos" -> Fn("acos", y); "tan" -> Fn("atan", y); "asin" -> Fn("sin", y); "acos" -> Fn("cos", y); "atan" -> Fn("tan", y)
                "ln" -> Op('^', E_NUM, y); "log" -> Op('^', Num(BigDecimal.TEN), y); "abs" -> y
                else -> return null
            })
        }
    }

    companion object { private val ONE = Num(BigDecimal.ONE) }
}

fun equation(text: String): Equation {
    val parts = text.split('=')
    if (parts.size != 2) throw CalcError("Write it with one =, for example U = R × I")
    if (parts.any { it.isBlank() }) throw CalcError("Something is missing next to the =")
    val e = Equation(Parser(parts[0], true).all(), Parser(parts[1], true).all())
    if (e.names.size < 2) throw CalcError("A formula needs at least two quantities")
    if (e.names.size > 12) throw CalcError("At most 12 quantities")
    return e
}

/** Eine Größe. [unit] ist die Einheit, in der die Formel rechnet, [start] ein üblicher Wert. */
data class Quantity(val symbol: String, val name: String = "", val unit: String = "", val start: String = "")
data class Formula(val id: String, val name: String, val group: String, val text: String, val quantities: List<Quantity>, val note: String = "", val own: Boolean = false, /** Was man meistens sucht. Leer: die erste Größe ohne üblichen Wert. */ val usual: String = "") {
    val equation: Equation by lazy { equation(text) }
    fun quantity(symbol: String) = quantities.firstOrNull { it.symbol == symbol } ?: Quantity(symbol)
}

/** Andere Einheiten zu einer Einheit, mit Faktor. */
val UNITS: Map<String, List<Pair<String, String>>> = mapOf(
    "V" to listOf("mV" to "0.001", "V" to "1", "kV" to "1000"),
    "A" to listOf("mA" to "0.001", "A" to "1", "kA" to "1000"),
    "Ω" to listOf("mΩ" to "0.001", "Ω" to "1", "kΩ" to "1000", "MΩ" to "1000000"),
    "W" to listOf("mW" to "0.001", "W" to "1", "kW" to "1000", "MW" to "1000000", "hp" to "745.7", "CV" to "735.49875"),
    "VA" to listOf("VA" to "1", "kVA" to "1000", "MVA" to "1000000"),
    "var" to listOf("var" to "1", "kvar" to "1000"),
    "µF" to listOf("pF" to "0.000001", "nF" to "0.001", "µF" to "1", "mF" to "1000"),
    "H" to listOf("µH" to "0.000001", "mH" to "0.001", "H" to "1"),
    "Hz" to listOf("Hz" to "1", "kHz" to "1000", "MHz" to "1000000"),
    "m" to listOf("mm" to "0.001", "cm" to "0.01", "m" to "1", "km" to "1000", "in" to "0.0254", "ft" to "0.3048"),
    "mm" to listOf("mm" to "1", "cm" to "10", "m" to "1000", "in" to "25.4"),
    "cm" to listOf("mm" to "0.1", "cm" to "1", "m" to "100", "in" to "2.54"),
    "h" to listOf("s" to "0.00027777777777777777777777777778", "min" to "0.016666666666666666666666666667", "h" to "1", "days" to "24"),
    "s" to listOf("ms" to "0.001", "s" to "1", "min" to "60", "h" to "3600"),
    "Nm" to listOf("Nm" to "1", "kNm" to "1000", "kgf·m" to "9.80665", "lbf·ft" to "1.3558179483314"),
    "kg" to listOf("g" to "0.001", "kg" to "1", "t" to "1000", "lb" to "0.45359237"),
)
fun units(unit: String): List<String> = UNITS[unit]?.map { it.first } ?: listOf(unit).filter { it.isNotEmpty() }
fun factor(unit: String, shown: String): BigDecimal = BigDecimal(UNITS[unit]?.firstOrNull { it.first == shown }?.second ?: "1")

/** Übliche Querschnitte in mm². */
val SIZES = listOf("0.5", "0.75", "1", "1.5", "2.5", "4", "6", "10", "16", "25", "35", "50", "70", "95", "120", "150", "185", "240", "300").map(::BigDecimal)
fun nextSize(area: BigDecimal): BigDecimal? = SIZES.firstOrNull { it >= area }

class Answer(val value: BigDecimal, /** Die umgestellte Formel. */ val steps: String)

/** Rechnet [find] aus. [values] stehen in der angezeigten Einheit [shown]. */
fun Formula.answer(find: String, values: Map<String, BigDecimal>, shown: Map<String, String> = emptyMap()): Answer {
    val n = equation.solve(find) ?: throw CalcError("$find appears more than once, so it can't be isolated")
    fun f(s: String) = quantity(s).unit.let { u -> factor(u, shown[s] ?: u) }
    val v = n.eval(true) { s -> (values[s] ?: throw CalcError("Enter $s")).multiply(f(s), EXACT) }
    return Answer(v.divide(f(find), EXACT), "$find = ${n.text()}")
}
