package com.xaytag.app.data

import java.util.Date
import java.util.Locale

data class Money(val code: String, val name: String, val places: Int, val countries: String)

/** Alle Währungen, die heute irgendwo gelten, mit Namen aus Android. Kein Krypto, keine alten wie die Mark. */
object Currencies {
    val all: Map<String, Money> by lazy {
        val now = Date()
        val used = HashMap<String, MutableList<String>>()
        for (c in Locale.getISOCountries()) {
            val place = Locale("", c)
            val codes = runCatching { android.icu.util.Currency.getAvailableCurrencyCodes(android.icu.util.ULocale.forLocale(place), now) }.getOrNull() ?: continue
            codes.forEach { used.getOrPut(it) { ArrayList() } += place.getDisplayCountry(Locale.ENGLISH) }
        }
        used.mapNotNull { (code, places) ->
            runCatching { android.icu.util.Currency.getInstance(code) }.getOrNull()?.let { code to Money(code, it.getDisplayName(Locale.ENGLISH), it.defaultFractionDigits, places.joinToString()) }
        }.toMap()
    }

    fun of(code: String) = all[code] ?: Money(code, code, 2, "")

    fun of(country: Locale): String? = runCatching { java.util.Currency.getInstance(country) }.getOrNull()?.currencyCode?.takeIf { it in all }

    fun search(text: String): List<Money> {
        val t = text.trim().lowercase()
        return all.values.filter { t.isEmpty() || it.code.lowercase().startsWith(t) || it.name.lowercase().contains(t) || it.countries.lowercase().contains(t) }
            .sortedWith(compareBy({ t.isNotEmpty() && it.code.lowercase() != t }, { t.isNotEmpty() && !it.name.lowercase().contains(t) }, { it.name }))
    }
}
