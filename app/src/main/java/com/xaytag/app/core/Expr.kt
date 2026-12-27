package com.xaytag.app.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/** Fehler, den man so anzeigen kann. */
class CalcError(text: String) : Exception(text)

/** Grundrechenarten rechnen dezimal und genau, 0.1 + 0.2 ist 0.3. Nur Winkel, Wurzeln und Logarithmen laufen über Kommazahlen mit 15 Stellen. */
val EXACT: MathContext = MathContext(34, RoundingMode.HALF_EVEN)
private val ROUGH = MathContext(15, RoundingMode.HALF_EVEN)
private const val LIMIT = 9999

sealed interface Node
data class Num(val v: BigDecimal, /** So wurde es geschrieben, etwa π. */ val name: String? = null) : Node
data class Var(val name: String) : Node
data class Op(val op: Char, val a: Node, val b: Node) : Node
data class Neg(val a: Node) : Node
data class Fn(val name: String, val a: Node) : Node
data class Pct(val a: Node) : Node
data class Fact(val a: Node) : Node

val FUNCTIONS = setOf("sin", "cos", "tan", "asin", "acos", "atan", "ln", "log", "sqrt", "abs")
val PI_NUM = Num(BigDecimal("3.141592653589793238462643383279503"), "π")
val E_NUM = Num(BigDecimal("2.718281828459045235360287471352662"), "e")

private val NUMBER = Regex("(\\d+(\\.\\d*)?|\\.\\d+)([Ee][+\\-−]?\\d+)?")
private val NAME = Regex("[\\p{L}_][\\p{L}\\p{Nd}_]*")

/** Liest eine Rechnung. [variables] erlaubt freie Namen, sonst sind nur Funktionen, π und e bekannt. */
class Parser(text: String, private val variables: Boolean = false) {
    private val s = text
    private var at = 0
    private var depth = 0

    fun all(): Node { val n = sum(); space(); if (at < s.length) throw bad(); return n }

    private fun bad() = CalcError(if (at >= s.length) "Not finished yet" else "Unexpected \"${s[at]}\"")
    private fun space() { while (at < s.length && s[at].isWhitespace()) at++ }
    private fun peek(): Char? { space(); return s.getOrNull(at) }
    private fun take(vararg c: Char): Char? = peek()?.takeIf { it in c }?.also { at++ }

    private fun sum(): Node {
        if (++depth > 200) throw CalcError("Too many brackets")
        var n = product()
        while (true) { val o = take('+', '-', '−') ?: break; n = Op(if (o == '+') '+' else '-', n, product()) }
        depth--
        return n
    }

    private fun product(): Node {
        var n = signed()
        while (true) {
            val o = take('×', '*', '·', '÷', '/', ':')
            n = when {
                o == null -> { val c = peek() ?: break; if (c == '(' || c == '√' || c.isLetter() || c.isDigit() && s[at - 1] == ')') Op('*', n, signed()) else break }
                o == '÷' || o == '/' || o == ':' -> Op('/', n, signed())
                else -> Op('*', n, signed())
            }
        }
        return n
    }

    private fun signed(): Node = when (take('-', '−', '+')) { null -> power(); '+' -> signed(); else -> Neg(signed()) }

    private fun power(): Node { val base = after(); return if (take('^') != null) Op('^', base, signed()) else base }

    private fun after(): Node {
        var n = value()
        while (true) n = when (take('!', '%', '²', '³')) { '!' -> Fact(n); '%' -> Pct(n); '²' -> Op('^', n, Num(BigDecimal(2))); '³' -> Op('^', n, Num(BigDecimal(3))); else -> return n }
    }

    private fun value(): Node {
        val c = peek() ?: throw bad()
        if (c == '(') { at++; val n = sum(); close(); return n }
        if (c == '√') { at++; return Fn("sqrt", if (peek() == '√') value() else after0()) }
        NUMBER.matchAt(s, at)?.let { m ->
            at += m.value.length
            if ((m.groupValues[3].drop(1).replace('−', '-').toIntOrNull() ?: if (m.groupValues[3].isEmpty()) 0 else LIMIT + 1).let { abs(it) > LIMIT }) throw CalcError("Too large")
            return Num(BigDecimal(m.value.replace('−', '-').let { if (it.endsWith(".")) it + "0" else it.replace(".E", ".0E").replace(".e", ".0e") }))
        }
        val name = NAME.matchAt(s, at)?.value ?: throw bad()
        at += name.length
        if (name in FUNCTIONS) { if (take('(') == null) throw CalcError("$name needs brackets"); val n = sum(); close(); return Fn(name, n) }
        return when (name) { "π", "pi" -> PI_NUM; "e" -> E_NUM; else -> if (variables) Var(name) else throw CalcError("Unknown: $name") }
    }

    /** √9² ist (√9)², √(2+7) alles in der Klammer. */
    private fun after0(): Node = value()
    /** Fehlende Klammern am Ende sind erlaubt. */
    private fun close() { if (take(')') == null && peek() != null) throw bad() }
}

fun Node.names(): List<String> = when (this) {
    is Var -> listOf(name); is Num -> emptyList(); is Op -> a.names() + b.names(); is Neg -> a.names(); is Fn -> a.names(); is Pct -> a.names(); is Fact -> a.names()
}

private fun rough(d: Double): BigDecimal {
    if (d.isNaN()) throw CalcError("Not possible"); if (d.isInfinite()) throw CalcError("Too large")
    return BigDecimal(d).round(ROUGH)
}

fun Node.eval(degrees: Boolean = true, values: (String) -> BigDecimal = { throw CalcError("Unknown: $it") }): BigDecimal {
    fun go(n: Node): BigDecimal = when (n) {
        is Num -> n.v
        is Var -> values(n.name)
        is Neg -> go(n.a).negate()
        is Pct -> go(n.a).divide(BigDecimal(100), EXACT)
        is Fact -> factorial(go(n.a))
        is Fn -> function(n.name, go(n.a), degrees)
        is Op -> {
            val a = go(n.a)
            // 100 + 10 % meint 110, wie auf jedem Taschenrechner
            val b = if (n.b is Pct && n.op in "+-") a.multiply(go(n.b), EXACT) else go(n.b)
            when (n.op) {
                '+' -> a.add(b, EXACT); '-' -> a.subtract(b, EXACT); '*' -> a.multiply(b, EXACT)
                '/' -> if (b.signum() == 0) throw CalcError("Can't divide by zero") else a.divide(b, EXACT)
                else -> raise(a, b)
            }
        }
    }
    return go(this).also { if (it.signum() != 0 && abs(it.precision() - it.scale().toLong()) > LIMIT) throw CalcError("Too large") }
}

private fun raise(a: BigDecimal, b: BigDecimal): BigDecimal {
    val n = runCatching { b.intValueExact() }.getOrNull()
    if (a.signum() == 0) return if (b.signum() > 0) BigDecimal.ZERO else if (b.signum() == 0) BigDecimal.ONE else throw CalcError("Can't divide by zero")
    if (n != null && abs(n) <= LIMIT) {
        if (abs(n) * abs(a.precision() - a.scale() - 1.0) > LIMIT) throw CalcError("Too large")
        return if (n >= 0) a.pow(n, EXACT) else BigDecimal.ONE.divide(a.pow(-n, EXACT), EXACT)
    }
    // Ungerade Wurzeln aus negativen Zahlen, etwa (−8)^(1/3)
    if (a.signum() < 0) {
        val root = runCatching { BigDecimal.ONE.divide(b, EXACT).setScale(0, RoundingMode.HALF_EVEN).intValueExact() }.getOrNull()
        if (root != null && root % 2 != 0 && BigDecimal.ONE.divide(BigDecimal(root), EXACT).subtract(b).abs() < BigDecimal("1E-30")) return rough(Math.pow(-a.toDouble(), b.toDouble())).negate()
        throw CalcError("Not possible")
    }
    return rough(Math.pow(a.toDouble(), b.toDouble()))
}

private fun factorial(a: BigDecimal): BigDecimal {
    val n = runCatching { a.intValueExact() }.getOrNull()?.takeIf { it >= 0 } ?: throw CalcError("Only whole numbers have a factorial")
    if (n > 1000) throw CalcError("Too large")
    return (2..n).fold(BigDecimal.ONE) { r, i -> r.multiply(BigDecimal(i), EXACT) }
}

private fun function(name: String, a: BigDecimal, degrees: Boolean): BigDecimal {
    val x = a.toDouble()
    // Ganze Vielfache von 90 Grad genau, sonst wäre cos 90 nicht null
    fun angle(f: (Double) -> Double, table: List<Int?>): BigDecimal {
        if (!degrees) return f(x).let { if (abs(it) < 1e-15) BigDecimal.ZERO else rough(it) }
        val turn = a.remainder(BigDecimal(360)).let { if (it.signum() < 0) it.add(BigDecimal(360)) else it }
        val q = turn.divide(BigDecimal(90), EXACT)
        if (q.stripTrailingZeros().scale() <= 0) return BigDecimal(table[q.toInt() % 4] ?: throw CalcError("Not possible"))
        return rough(f(Math.toRadians(turn.toDouble())))
    }
    fun back(v: Double) = rough(if (degrees) Math.toDegrees(v) else v)
    return when (name) {
        "sin" -> angle(Math::sin, listOf(0, 1, 0, -1)); "cos" -> angle(Math::cos, listOf(1, 0, -1, 0)); "tan" -> angle(Math::tan, listOf(0, null, 0, null))
        "asin" -> back(Math.asin(x)); "acos" -> back(Math.acos(x)); "atan" -> back(Math.atan(x))
        "ln" -> if (a.signum() <= 0) throw CalcError("Not possible") else rough(Math.log(x))
        "log" -> if (a.signum() <= 0) throw CalcError("Not possible") else rough(Math.log10(x))
        "sqrt" -> if (a.signum() < 0) throw CalcError("No root of a negative number") else a.sqrt(EXACT)
        "abs" -> a.abs()
        else -> throw CalcError("Unknown: $name")
    }
}

/** Schreibt eine Rechnung mit so wenig Klammern wie nötig. */
fun Node.text(): String {
    fun rank(n: Node): Int = when (n) { is Op -> when (n.op) { '+', '-' -> 1; '*', '/' -> 2; else -> 4 }; is Neg -> 1; is Fn -> if (n.name == "sqrt") 5 else 6; else -> 6 }
    fun put(n: Node, need: Int): String {
        val t = when (n) {
            is Num -> n.name ?: n.v.toPlainString(); is Var -> n.name; is Neg -> "−" + put(n.a, 2); is Pct -> put(n.a, 5) + "%"; is Fact -> put(n.a, 5) + "!"
            is Fn -> if (n.name == "sqrt") (if (rank(n.a) == 6) "√${put(n.a, 6)}" else "√(${put(n.a, 0)})") else "${n.name}(${put(n.a, 0)})"
            is Op -> when (n.op) {
                '+' -> "${put(n.a, 1)} + ${put(n.b, 2)}"; '-' -> "${put(n.a, 1)} − ${put(n.b, 2)}"; '*' -> "${put(n.a, 2)} × ${put(n.b, 2 + if (n.b is Op && n.b.op == '/') 1 else 0)}"; '/' -> "${put(n.a, 2)} ÷ ${put(n.b, 3)}"
                else -> if (n.b == Num(BigDecimal(2))) "${put(n.a, 5)}²" else "${put(n.a, 5)}^${put(n.b, 5)}"
            }
        }
        return if (rank(n) < need) "($t)" else t
    }
    return put(this, 0)
}
