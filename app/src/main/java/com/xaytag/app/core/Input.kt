package com.xaytag.app.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val OPS = "+−×÷^"
private val WORD = Regex("(asin|acos|atan|sin|cos|tan|ln|log)\\($")

/** Was gerade getippt ist, immer mit Punkt als Komma. [done] heißt, es ist ein Ergebnis: Eine Ziffer beginnt dann neu, ein Rechenzeichen rechnet weiter. */
data class Input(val text: String = "", val cursor: Int = text.length, val done: Boolean = false) {
    private val before get() = text.substring(0, cursor)
    private val last get() = before.lastOrNull()
    /** Steht vor der Schreibmarke etwas, womit man weiterrechnen kann? */
    private val value get() = last?.let { it.isDigit() || it in ".)πe!%²" } == true
    private fun put(s: String, base: Input = this) = Input(base.text.substring(0, base.cursor) + s + base.text.substring(base.cursor), base.cursor + s.length)

    fun type(k: String): Input {
        val fresh = if (done) Input() else this
        return when {
            text.length > 300 -> this
            k.length == 1 && k[0].isDigit() -> fresh.digit(k)
            k == "." -> fresh.point()
            k in listOf("+", "−", "×", "÷", "^") -> copy(done = false).operator(k)
            k in listOf("%", "!", "²") -> if (value) put(k) else this
            k == "()" -> {
                val open = fresh.before.count { it == '(' } - fresh.before.count { it == ')' }
                if (open > 0 && fresh.value) fresh.put(")") else fresh.put("(")
            }
            else -> fresh.put(k)
        }
    }

    private fun digit(k: String): Input {
        // Keine führenden Nullen: aus 0 und 5 wird 5
        val number = before.takeLastWhile { it.isDigit() || it == '.' }
        val next = text.getOrNull(cursor)
        if (number == "0" && next?.isDigit() != true && next != '.') return Input(before.dropLast(1) + k + text.substring(cursor), cursor)
        return put(k)
    }

    private fun point(): Input {
        val a = before.takeLastWhile { it.isDigit() || it == '.' }; val b = text.substring(cursor).takeWhile { it.isDigit() || it == '.' }
        return if ('.' in a || '.' in b) this else put(if (a.isEmpty()) "0." else ".")
    }

    private fun operator(k: String): Input {
        if (last == null || last == '(') return if (k == "−") put(k) else this
        if (last!! !in OPS) return put(k)
        // Minus darf hinter Mal, Geteilt und Hoch stehen: 5 × −3
        if (k == "−" && last in listOf('×', '÷', '^')) return put(k)
        val cut = before.trimEnd { it in OPS }
        return if (cut.isEmpty() || cut.endsWith('(')) this else Input(cut + k + text.substring(cursor), cut.length + 1)
    }

    fun erase(): Input {
        if (done) return Input()
        if (cursor == 0) return this
        val n = WORD.find(before)?.value?.length ?: 1
        return Input(before.dropLast(n) + text.substring(cursor), cursor - n)
    }

    fun move(to: Int): Input {
        // Nicht mitten in ein Wort wie sin(
        val at = to.coerceIn(0, text.length)
        val inside = Regex("(asin|acos|atan|sin|cos|tan|ln|log)\\(").findAll(text).firstOrNull { at > it.range.first && at <= it.range.last }
        return copy(cursor = inside?.let { it.range.last + 1 } ?: at, done = false)
    }

    /** Vorschau, auch wenn hinten noch ein Rechenzeichen offen ist. */
    fun preview(degrees: Boolean, carry: Carry? = null): BigDecimal? {
        val t = text.trimEnd { it in OPS || it == '(' || it == '√' }
        if (t.isEmpty() || t.all { it.isDigit() || it == '.' }) return null
        return runCatching { evaluate(t, degrees, carry) }.getOrNull()
    }
}

/** Zahlen anzeigen: Punkt oder Komma, mit Tausendern. */
class Format(val comma: Boolean, private val digits: Int = 12) {
    val point = if (comma) ',' else '.'
    val group = if (comma) '.' else ','

    private fun grouped(whole: String) = whole.reversed().chunked(3).joinToString("$group").reversed()

    /** Gerundet auf [digits] gültige Stellen, sehr große und kleine Zahlen mit Zehnerpotenz. */
    fun show(v: BigDecimal, places: Int? = null): String = plain(v, places).let(::dress)

    /** Dasselbe ohne Tausender und mit Punkt, zum Weiterrechnen. */
    fun plain(v: BigDecimal, places: Int? = null): String {
        if (v.signum() == 0) return "0"
        val r = if (places != null) v.setScale(places, RoundingMode.HALF_UP) else if (v.precision() - v.scale() <= 15 && v.stripTrailingZeros().scale() <= 0) v.setScale(0) else v.round(MathContext(digits, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (r.signum() == 0) return if (places == null) "0" else r.toPlainString()
        val e = r.precision() - r.scale() - 1
        val t = if (places == null && (e >= 15 || e < -8)) r.unscaledValue().abs().toString().trimEnd('0').ifEmpty { "0" }.let { m -> (if (r.signum() < 0) "-" else "") + m[0] + (if (m.length > 1) "." + m.drop(1) else "") + "E" + e } else r.toPlainString()
        return t.replace('-', '−')
    }

    /** Setzt Tausender in alle Zahlen eines Textes. */
    fun dress(text: String): String = lay(text).first

    /** Wie [dress], dazu für jede Stelle der Anzeige die Stelle im getippten Text. */
    fun lay(text: String): Pair<String, IntArray> {
        val out = StringBuilder(); val map = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val whole = text.substring(i).takeWhile { it.isDigit() }
            if (whole.isEmpty() || i > 0 && (text[i - 1] == '.' || text[i - 1] == 'E' || text[i - 1] == '−' && text.getOrNull(i - 2) == 'E')) {
                // Nachkommastellen und Exponenten am Stück
                val n = maxOf(whole.length, 1)
                repeat(n) { k -> map += i + k; out.append(if (text[i + k] == '.') point else text[i + k]) }
                i += n
            } else {
                grouped(whole).let { g -> var k = i; g.forEach { c -> map += k; out.append(c); if (c != group) k++ } }
                i += whole.length
            }
        }
        map += text.length
        return out.toString() to map.toIntArray()
    }
}

/** Liest Eingefügtes und Textfelder, auch kleine Rechnungen. 7.000 ist je nach Einstellung siebentausend oder sieben, 7.5 immer siebeneinhalb. */
fun typed(text: String, comma: Boolean): BigDecimal? {
    val dec = if (comma) ',' else '.'; val sep = if (comma) '.' else ','
    val t = Regex("[\\d.,]+").replace(text.trim().replace(Regex("[\\s'’]"), "")) { m ->
        val s = m.value
        val grouped = Regex("[1-9]\\d{0,2}([.,]\\d{3})+").matches(s) && s.none { it == dec }
        when {
            '.' in s && ',' in s -> if (s.lastIndexOf('.') > s.lastIndexOf(',')) s.replace(",", "") else s.replace(".", "").replace(',', '.')
            grouped && sep in s || s.count { it == '.' || it == ',' } > 1 -> s.replace(".", "").replace(",", "")
            else -> s.replace(',', '.')
        }
    }
    if (t.isEmpty()) return null
    return runCatching { Parser(t).all().eval() }.getOrNull()
}

/** Das letzte Ergebnis mit allen Stellen, damit 1 ÷ 3 = × 3 wieder genau 1 ist, obwohl nur 12 Stellen dastehen. */
data class Carry(val shown: String, val exact: BigDecimal)

fun evaluate(text: String, degrees: Boolean, carry: Carry? = null): BigDecimal {
    val shown = carry?.shown?.removePrefix("−").orEmpty()
    val sign = if (carry?.shown?.startsWith("−") == true) "−" else ""
    if (carry != null && shown.isNotEmpty() && text.startsWith(sign + shown) && text.getOrNull(sign.length + shown.length).let { it == null || !it.isDigit() && it != '.' && it != 'E' })
        return Parser("$sign(ans)" + text.substring(sign.length + shown.length), true).all().eval(degrees) { if (it == "ans") carry.exact.abs() else throw CalcError("Unknown: $it") }
    return Parser(text).all().eval(degrees)
}
