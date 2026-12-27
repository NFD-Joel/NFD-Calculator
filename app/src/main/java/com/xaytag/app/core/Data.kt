package com.xaytag.app.core

import java.math.BigDecimal

data class Settings(
    val start: String = "calculator", val comma: Boolean = false, val degrees: Boolean = true, val scientific: Boolean = true, val digits: Int = 12, val vibrate: Boolean = true,
    val home: String = "USD", val autoRates: Boolean = true,
)
data class Entry(val id: Long, val text: String, val result: String)
/** Was man in einer Formel zuletzt eingetragen hat. */
data class Filled(val find: String, val values: Map<String, String> = emptyMap(), val units: Map<String, String> = emptyMap())

data class Data(
    val settings: Settings = Settings(), val history: List<Entry> = emptyList(), val own: List<Formula> = emptyList(), val stars: Set<String> = emptySet(), val filled: Map<String, Filled> = emptyMap(),
    val currencies: List<String> = listOf("USD", "EUR"), val rates: Map<String, OwnRate> = emptyMap(),
)
const val MAX_HISTORY = 300

fun Data.map() = linkedMapOf<String, Any?>(
    "app" to "NFD Calculator", "format" to 1,
    "settings" to settings.run { linkedMapOf("start" to start, "comma" to comma, "degrees" to degrees, "scientific" to scientific, "digits" to digits, "vibrate" to vibrate, "home" to home, "autoRates" to autoRates) },
    "formulas" to own.map { f -> linkedMapOf("id" to f.id, "name" to f.name, "text" to f.text, "note" to f.note, "quantities" to f.quantities.map { linkedMapOf("symbol" to it.symbol, "name" to it.name, "unit" to it.unit, "start" to it.start) }) },
    "favorites" to stars.toList(), "currencies" to currencies, "ownRates" to rates.mapValues { (_, r) -> linkedMapOf("base" to r.base, "value" to r.value.toPlainString()) },
    "history" to history.map { linkedMapOf("id" to it.id, "text" to it.text, "result" to it.result) },
    "filled" to filled.mapValues { (_, f) -> linkedMapOf("find" to f.find, "values" to f.values, "units" to f.units) },
)

private class Part(any: Any?) {
    val m = any as? Map<*, *> ?: emptyMap<Any, Any>()
    fun text(k: String, or: String = "", max: Int = 300) = (m[k] as? String)?.take(max) ?: or
    fun flag(k: String, or: Boolean) = m[k] as? Boolean ?: or
    fun list(k: String) = m[k] as? List<*> ?: emptyList<Any>()
    fun strings(k: String) = (m[k] as? Map<*, *>).orEmpty().entries.mapNotNull { (a, b) -> if (a is String && b is String) a to b.take(300) else null }.toMap()
}
private val CODE = Regex("[A-Z]{3}")

/** Liest auch Dateien, in denen etwas fehlt oder nicht stimmt. Ein kaputter Eintrag kostet nie die anderen. */
fun readData(any: Any?): Data {
    val p = Part(any); val s = Part(p.m["settings"]); val d = Settings()
    val own = p.list("formulas").map(::Part).mapNotNull { f ->
        val text = f.text("text").takeIf { runCatching { equation(it) }.isSuccess } ?: return@mapNotNull null
        val id = f.text("id").takeIf { it.isNotEmpty() && LIBRARY.none { l -> l.id == it } } ?: return@mapNotNull null
        Formula(id, f.text("name", max = 100).ifBlank { text }, "", text, f.list("quantities").map(::Part).map { Quantity(it.text("symbol", max = 30), it.text("name", max = 100), it.text("unit", max = 20), it.text("start", max = 30)) }, f.text("note", max = 1000), true)
    }.distinctBy { it.id }
    return Data(
        Settings(
            s.text("start", d.start), s.flag("comma", d.comma), s.flag("degrees", d.degrees), s.flag("scientific", d.scientific), (s.m["digits"] as? Number)?.toInt()?.coerceIn(4, 15) ?: d.digits, s.flag("vibrate", d.vibrate),
            s.text("home", d.home).takeIf(CODE::matches) ?: d.home, s.flag("autoRates", d.autoRates),
        ),
        p.list("history").map(::Part).mapNotNull { h -> (h.m["id"] as? Number)?.let { Entry(it.toLong(), h.text("text"), h.text("result")) }?.takeIf { it.text.isNotEmpty() && it.result.isNotEmpty() } }.distinctBy { it.id }.takeLast(MAX_HISTORY),
        own, p.list("favorites").filterIsInstance<String>().toSet(),
        (p.m["filled"] as? Map<*, *>).orEmpty().entries.associate { (k, v) -> "$k" to Part(v).let { Filled(it.text("find"), it.strings("values"), it.strings("units")) } },
        p.list("currencies").filterIsInstance<String>().filter(CODE::matches).distinct().ifEmpty { listOf("USD", "EUR") },
        (p.m["ownRates"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) ->
            val r = Part(v); val n = runCatching { BigDecimal(r.text("value")) }.getOrNull()?.takeIf { it.signum() > 0 }
            if (n == null || !CODE.matches("$k") || !CODE.matches(r.text("base")) || r.text("base") == k) null else "$k" to OwnRate(r.text("base"), n)
        }.toMap(),
    )
}

/** Aus der Sicherung kommt dazu, was fehlt. Eigenes wird nie überschrieben. */
fun Data.merge(b: Data) = copy(
    own = own + b.own.filter { f -> own.none { it.id == f.id } }, stars = stars + b.stars, currencies = (currencies + b.currencies).distinct(), rates = b.rates + rates, filled = b.filled + filled,
    history = (history + b.history.filter { h -> history.none { it.id == h.id } }).sortedBy { it.id }.takeLast(MAX_HISTORY),
)
