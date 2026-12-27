package com.xaytag.app.core

import java.math.BigDecimal
import java.time.LocalDate

/** Kurse eines Tages: so viel bekommt man für einen Dollar. */
data class Rates(val day: LocalDate, val perDollar: Map<String, BigDecimal>)

/** Eigener Kurs, etwa vom Wechselhaus: 1 Einheit kostet [value] in [base]. */
data class OwnRate(val base: String, val value: BigDecimal)

/** Liest die Antwort der Quelle. Unbrauchbares wird abgelehnt, dann bleiben die alten Kurse. */
fun readRates(text: String, known: (String) -> Boolean): Rates {
    val m = runCatching { Json.read(text) as Map<*, *> }.getOrNull() ?: throw CalcError("The answer can't be read")
    val day = runCatching { LocalDate.parse(m["date"] as String) }.getOrNull() ?: throw CalcError("The answer has no date")
    val list = (m["usd"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) ->
        val code = "$k".uppercase()
        val n = (v as? Number)?.let { runCatching { BigDecimal(it.toString()) }.getOrNull() }
        if (n == null || n.signum() <= 0 || !known(code)) null else code to n
    }.toMap() + ("USD" to BigDecimal.ONE)
    // Grob falsche Daten erkennt man am Euro
    val euro = list["EUR"]?.toDouble()
    if (euro == null || euro !in 0.3..3.0 || list.size < 50) throw CalcError("The answer looks wrong")
    return Rates(day, list)
}

/** Wert einer Einheit in Dollar. */
fun price(code: String, rates: Rates?, own: Map<String, OwnRate>): BigDecimal? {
    fun official(c: String) = rates?.perDollar?.get(c)?.let { BigDecimal.ONE.divide(it, EXACT) }
    val o = own[code] ?: return official(code)
    return official(o.base)?.multiply(o.value, EXACT)
}

fun convert(amount: BigDecimal, from: String, to: String, rates: Rates?, own: Map<String, OwnRate>): BigDecimal? {
    if (from == to) return amount
    // Mit eigenem Kurs geht genau dieses Paar auch ganz ohne Internet
    own[from]?.takeIf { it.base == to }?.let { return amount.multiply(it.value, EXACT) }
    own[to]?.takeIf { it.base == from }?.let { return amount.divide(it.value, EXACT) }
    val a = price(from, rates, own) ?: return null
    val b = price(to, rates, own) ?: return null
    return amount.multiply(a, EXACT).divide(b, EXACT)
}

/** Nachkommastellen für einen Betrag: übliche der Währung, bei Kleinstbeträgen mehr, damit nie nur 0 dasteht. */
fun places(v: BigDecimal, usual: Int): Int {
    if (v.signum() == 0) return 0
    val e = v.precision() - v.scale() - 1
    return if (e >= 0) usual else maxOf(usual, 3 - e).coerceAtMost(12)
}
