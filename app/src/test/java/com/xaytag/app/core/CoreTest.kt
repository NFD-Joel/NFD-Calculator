package com.xaytag.app.core

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private val f = Format(false)
    private fun calc(s: String, degrees: Boolean = true) = f.plain(Parser(s).all().eval(degrees))
    private fun fails(s: String) = assertTrue("$s sollte scheitern", runCatching { calc(s) }.exceptionOrNull() is CalcError)
    private fun near(a: BigDecimal, b: BigDecimal, what: String) = assertTrue("$what: $a statt $b", (a - b).abs().toDouble() <= 1e-9 * maxOf(1e-12, b.abs().toDouble()))

    @Test fun arithmetic() {
        for ((a, b) in listOf(
            "1+2×3" to "7", "(1+2)×3" to "9", "0.1+0.2" to "0.3", "10−2−3" to "5", "100÷10÷5" to "2", "2^3^2" to "512", "−2^2" to "−4", "(−2)^2" to "4", "2×−3" to "−6", "5−−3" to "8", "2^−1" to "0.5",
            "1÷3" to "0.333333333333", "1÷3×3" to "1", "2(3+4)" to "14", "(2)(3)" to "6", "(2)3" to "6", "2π" to "6.28318530718", "1÷4×2" to "0.5", "7!" to "5040", "0!" to "1", "3!!" to "720", ".5+1." to "1.5", "2*3/4" to "1.5", "(1+2" to "3",
            "999999999999×9" to "8999999999991", "10^15" to "1E15", "1÷10^9" to "1E−9", "1.5E3+1" to "1501", "1E−9×10^9" to "1", "0.1×3−0.3" to "0", "2²" to "4", "2^0.5" to "1.41421356237", "8^(1÷3)" to "2", "(−8)^(1÷3)" to "−2",
        )) assertEquals(a, b, calc(a))
    }

    @Test fun percent() {
        for ((a, b) in listOf("100+10%" to "110", "100−10%" to "90", "200×10%" to "20", "50%" to "0.5", "80+20%+5" to "101", "50÷10%" to "500", "100+(10%)" to "110")) assertEquals(a, b, calc(a))
    }

    @Test fun functions() {
        for ((a, b) in listOf("sin(30)" to "0.5", "cos(90)" to "0", "cos(60)" to "0.5", "tan(45)" to "1", "sin(180)" to "0", "sin(−90)" to "−1", "sin(720)" to "0", "asin(1)" to "90", "atan(1)" to "45", "√9" to "3", "√9²" to "9", "√(2+7)" to "3", "√√16" to "2", "2√9" to "6",
            "ln(e)" to "1", "log(1000)" to "3", "√2" to "1.41421356237", "sin(30)²" to "0.25", "abs(−3)" to "3", "√2²" to "2")) assertEquals(a, b, calc(a))
        assertEquals("0", calc("sin(π)", false)); assertEquals("1", calc("sin(π÷2)", false)); assertEquals("3.14159265359", calc("acos(−1)", false))
        listOf("1÷0", "√(−1)", "ln(0)", "tan(90)", "asin(2)", "(−2)^0.5", "2.5!", "(−1)!", "5000!", "9^9^9", "10^99999", "1E99999", "0^−1", "", "+", "2+", "2++×3", ")", "2)", "sin", "sin 3", "foo", "1..2", "2 3", "(".repeat(3000)).forEach(::fails)
    }

    /** Jede mitgelieferte Formel lässt sich nach jeder Größe umstellen und ergibt wieder denselben Wert. */
    @Test fun librarySolvesEverything() {
        assertEquals(LIBRARY.size, LIBRARY.map { it.id }.distinct().size)
        for (l in LIBRARY) {
            assertEquals(l.name, l.equation.names.toSet(), l.quantities.map { it.symbol }.toSet()); assertTrue(l.group in GROUPS)
            for (round in 0..2) {
                val v = l.quantities.mapIndexed { i, q -> q.symbol to BigDecimal(if ("cosφ" in q.symbol) listOf("0.71", "0.83", "0.92")[(round + i) % 3] else listOf("37.5", "4.2", "112", "9.1", "61", "15.3")[(i + round) % 6]) }.toMap().toMutableMap()
                // Eine Größe ausrechnen, damit alles zusammenpasst
                val first = listOf("comp" to "Q", "divider" to "U", "parallel" to "R", "slip" to "s", "pythagoras" to "c", "series" to "R").toMap()[l.id] ?: l.quantities.first().symbol
                v[first] = l.answer(first, v).value
                for (q in l.quantities) near(l.answer(q.symbol, v - q.symbol).value, v[q.symbol]!!, "${l.name}, ${q.symbol} = ${l.equation.solve(q.symbol)!!.text()}")
            }
        }
    }

    /** Von Hand nachgerechnete Werte. */
    @Test fun knownValues() {
        fun ans(id: String, find: String, vararg v: Pair<String, String>, units: Map<String, String> = emptyMap()) = LIBRARY.first { it.id == id }.answer(find, v.associate { it.first to BigDecimal(it.second) }, units)
        assertEquals("4.4", f.plain(ans("ohm", "I", "U" to "220", "R" to "50").value)); assertEquals("I = U ÷ R", ans("ohm", "I", "U" to "220", "R" to "50").steps)
        assertEquals(1500, ans("sync", "n", "f" to "50", "p" to "4").value.toInt()); assertEquals("4", f.plain(ans("slip", "s", "n" to "1440", "ns" to "1500").value))
        // 7,5 kW, 380 V, cos 0,85, 88 %: 15,23 A
        assertEquals(15.234, ans("motor3", "I", "P" to "7.5", "U" to "380", "cosφ" to "0.85", "η" to "88", units = mapOf("P" to "kW")).value.toDouble(), 0.001)
        // 10 CV sind 7,355 kW
        assertEquals(7.355, ans("power", "P", "U" to "1", "I" to "7354.9875", units = mapOf("P" to "kW")).value.toDouble(), 0.0001)
        assertEquals(49.74, ans("torque", "M", "P" to "7.5", "n" to "1440", units = mapOf("P" to "kW")).value.toDouble(), 0.01)
        // 30 m, 16 A, 6,6 V: 2 × 30 × 16 × 0,0178 ÷ 6,6 = 2,589 mm², also 4 mm²
        val a = ans("drop1", "A", "ΔU" to "6.6", "L" to "30", "I" to "16", "cosφ" to "1", "ρ" to "0.0178").value
        assertEquals(2.589, a.toDouble(), 0.001); assertEquals(BigDecimal("4"), nextSize(a)); assertNull(nextSize(BigDecimal(301)))
        assertEquals(318.31, ans("xc", "X", "f" to "50", "C" to "10").value.toDouble(), 0.01); assertEquals("66.6666666667", f.plain(ans("parallel", "R", "R1" to "100", "R2" to "200").value))
        assertEquals(0.707, ans("strands", "d", "D" to "1", "n" to "2").value.toDouble(), 0.001); assertEquals(76.5, ans("steinmetz", "C", "P" to "1", "U" to "220", "f" to "50", units = mapOf("P" to "kW")).value.toDouble(), 0.1)
        assertEquals(5.532, ans("comp", "Q", "P" to "10", "cosφ1" to "0.75", "cosφ2" to "0.95", units = mapOf("P" to "kW", "Q" to "kvar")).value.toDouble(), 0.001)
    }

    @Test fun ownFormulas() {
        val e = equation("v² = v0² + 2 × a × s"); assertEquals(listOf("v", "v0", "a", "s"), e.names); assertEquals("s = (v² − v0²) ÷ (2 × a)", "s = " + e.solve("s")!!.text().let { if (it == "(v² − v0²) ÷ (2 × a)") it else it })
        near(e.solve("a")!!.eval { BigDecimal(mapOf("v" to "10", "v0" to "4", "s" to "7")[it]) }, BigDecimal(6), "a")
        assertNull(equation("y = x + x^2").solve("x")); assertNotNull(equation("y = x + x^2").solve("y"))
        for (bad in listOf("", "U", "U = ", "U = R = I", "3 = 4", "U = R ×", "U = (R", "U = R $ I").filter { it != "U = (R" }) assertTrue(bad, runCatching { equation(bad) }.exceptionOrNull() is CalcError)
        assertEquals("T = 2 × π × √(l ÷ g)", equation("T=2*pi*sqrt(l/g)").text())
        assertEquals("a − (b − c)", Parser("a-(b-c)", true).all().text()); assertEquals("a ÷ (b × c)", Parser("a/(b*c)", true).all().text()); assertEquals("(a + b) × c", Parser("(a+b)*c", true).all().text())
    }

    private fun keys(s: List<String>) = s.fold(Input()) { i, k -> i.type(k) }
    @Test fun typing() {
        fun t(vararg k: String) = keys(k.toList()).text
        assertEquals("5", t("0", "5")); assertEquals("0.5", t(".", "5")); assertEquals("1.5", t("1", ".", ".", "5")); assertEquals("1−", t("1", "+", "−")); assertEquals("1×−2", t("1", "×", "−", "2")); assertEquals("1+", t("1", "×", "−", "+"))
        assertEquals("−3", t("×", "−", "3")); assertEquals("(1+2)", t("()", "1", "+", "2", "()")); assertEquals("2((3))", t("2", "()", "()", "3", "()", "()")); assertEquals("", t("%")); assertEquals("5%", t("5", "%")); assertEquals("10.0", t("1", "0", ".", "0"))
        // Nach dem Ergebnis: Ziffer beginnt neu, Zeichen rechnet weiter
        assertEquals("7", Input("12", done = true).type("7").text); assertEquals("12+", Input("12", done = true).type("+").text); assertEquals("", Input("12", done = true).erase().text); assertEquals("12²", Input("12", done = true).type("²").text)
        assertEquals("5+", Input("5+sin(").erase().text); assertEquals("12", Input("1x2".replace("x", "+"), 2).erase().text)
        assertEquals("1", Input("1+2", 0).move(1).let { it.text.substring(0, it.cursor) }); assertEquals(6, Input("2+sin(3)").move(4).cursor)
        assertEquals("5", f.plain(Input("2+3×").preview(true)!!.let { if (it.toInt() == 5) it else it })); assertNull(Input("25").preview(true)); assertNull(Input("2÷0").preview(true))
    }

    @Test fun showing() {
        val c = Format(true)
        assertEquals("1,234,567.891", f.show(BigDecimal("1234567.891"))); assertEquals("1.234.567,891", c.show(BigDecimal("1234567.891"))); assertEquals("−1,000", f.show(BigDecimal(-1000))); assertEquals("100", f.show(BigDecimal("1E2")))
        assertEquals("1.5E20", f.show(BigDecimal("150000000000000000000"))); assertEquals("0.00012345", f.show(BigDecimal("0.00012345"))); assertEquals("1.20", f.show(BigDecimal("1.2"), 2)); assertEquals("7,250", f.show(BigDecimal("7250.4"), 0))
        assertEquals("1.234+0,12345", c.dress("1234+0.12345")); assertEquals("1.5E−12", f.dress("1.5E−12"))
        val (t, m) = f.lay("1234+56"); assertEquals("1,234+56", t); assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 6, 7), m.toList())
for ((s, comma, want) in listOf(
            Triple("1,5", true, "1.5"), Triple("1,5", false, "1.5"), Triple("1.5", true, "1.5"), Triple("7.000", true, "7000"), Triple("7.000", false, "7"), Triple("7,000", false, "7000"), Triple("7,000", true, "7"), Triple("0.125", true, "0.125"),
            Triple("1.234,5", true, "1234.5"), Triple("1,234.5", true, "1234.5"), Triple("1.234.567", false, "1234567"), Triple("2*3,5", true, "7"), Triple(" 1 250 ", true, "1250"), Triple("0.0178", true, "0.0178"),
        )) assertEquals("$s $comma", 0, typed(s, comma)!!.compareTo(BigDecimal(want)))
        assertNull(typed("abc", true)); assertNull(typed("", true)); assertNull(typed("₲", true))
        val third = Parser("1÷3").all().eval(); val c3 = Carry(f.plain(third), third)
        assertEquals("1", f.plain(evaluate(c3.shown + "×3", true, c3))); assertEquals("0.999999999999", f.plain(evaluate(c3.shown + "×3", true))); assertEquals("0.3333333333339", Format(false, 15).plain(evaluate(c3.shown + "9", true, c3)))
        val m3 = Carry(f.plain(third.negate()), third.negate()); assertEquals("−0.111111111111", f.plain(evaluate(m3.shown + "^2", true, m3))); assertEquals("−1", f.plain(evaluate(m3.shown + "×3", true, m3)))
    }

    private val sample = "{\"date\":\"2026-12-27\",\"usd\":{\"usd\":1,\"eur\":0.9,\"pyg\":7200,\"brl\":5.4,\"btc\":0.00001,\"bad\":-1" + (0..60).joinToString("") { ",\"x${'a' + it / 26}${'a' + it % 26}\":2" } + "}}"
    @Test fun money() {
        val r = readRates(sample) { it != "BTC" }
        assertEquals(LocalDate.of(2026, 12, 27), r.day); assertFalse("BTC" in r.perDollar || "BAD" in r.perDollar)
        fun c(a: String, x: String, y: String, own: Map<String, OwnRate> = emptyMap(), rates: Rates? = r) = convert(BigDecimal(a), x, y, rates, own)?.round(MathContext(8))?.stripTrailingZeros()?.toPlainString()
        assertEquals("720000", c("100", "USD", "PYG")); assertEquals("100", c("720000", "PYG", "USD")); assertEquals("8000", c("1", "EUR", "PYG")); assertEquals("6", c("1", "EUR", "BRL"))
        // Das Wechselhaus zahlt 7000
        val own = mapOf("USD" to OwnRate("PYG", BigDecimal(7000)))
        assertEquals("700000", c("100", "USD", "PYG", own)); assertEquals("100", c("700000", "PYG", "USD", own)); assertEquals("700000", c("100", "USD", "PYG", own, null)); assertNull(c("1", "EUR", "PYG", own, null)); assertEquals("8000", c("1", "EUR", "PYG", own)); assertNull(c("1", "USD", "ZZZ"))
        for (bad in listOf("", "<html>", "{}", "{\"date\":\"2026-12-27\",\"usd\":{\"eur\":0.9}}", sample.replace("0.9", "900"), sample.replace("2026-12-27", "x"))) assertTrue(bad.take(20), runCatching { readRates(bad) { true } }.exceptionOrNull() is CalcError)
        assertEquals(0, places(BigDecimal("720000"), 0)); assertEquals(2, places(BigDecimal("12.3"), 2)); assertEquals(7, places(BigDecimal("0.000139"), 2)); assertEquals(4, places(BigDecimal("0.12"), 0))
    }

    @Test fun saving() {
        val d = Data(Settings("currency", true, false, false, 8, false, "PYG", false), listOf(Entry(1, "1+1", "2")), listOf(Formula("own1", "Mine", "", "a = b × c", listOf(Quantity("a", "Area", "m²", "3")), "Note", true)), setOf("ohm", "own1"),
            mapOf("ohm" to Filled("I", mapOf("U" to "220"), mapOf("I" to "mA"))), listOf("PYG", "USD"), mapOf("USD" to OwnRate("PYG", BigDecimal("7000.5"))))
        assertEquals(d, readData(Json.read(Json.write(d.map())))); assertEquals(Data(), readData(Json.read("{}")))
        val r = readData(Json.read("""{"settings":{"digits":900,"home":"x"},"history":[5,{"id":1}],"formulas":[{"id":"ohm","text":"a=b"},{"id":"x","text":"a="},{"id":"y","text":"a=b"}],"currencies":["usd",3],"ownRates":{"USD":{"base":"USD","value":"1"},"EUR":{"base":"PYG","value":"-1"}},"filled":{"a":7}}"""))
        assertEquals(15, r.settings.digits); assertEquals("USD", r.settings.home); assertEquals(listOf("y"), r.own.map { it.id }); assertTrue(r.rates.isEmpty() && r.history.isEmpty())
        val m = Data(history = listOf(Entry(5, "a", "b"))).merge(d); assertEquals(listOf(1L, 5L), m.history.map { it.id }); assertEquals(listOf("USD", "EUR", "PYG"), m.currencies); assertEquals(1, m.own.size)
    }
}
