package com.xaytag.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xaytag.app.App
import com.xaytag.app.R
import com.xaytag.app.core.*
import com.xaytag.app.data.Currencies
import com.xaytag.app.data.plural
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.launch

class Message(val text: String, val action: String = "Undo", val undo: (() -> Unit)? = null)

enum class Tab(val id: String, val label: String, val icon: Int) {
    CALC("calculator", "Calculator", R.drawable.calc), FORMULAS("formulas", "Formulas", R.drawable.formula), MONEY("currency", "Currency", R.drawable.money)
}

sealed interface Screen {
    class Use(val id: String, active: String) : Screen { var active by mutableStateOf(active); /** Der nächste Tastendruck beginnt die Zahl neu. */ var fresh by mutableStateOf(true) }
    class Edit(val first: Formula, val new: Boolean) : Screen { var draft by mutableStateOf(first) }
    data object AddMoney : Screen
    data object Settings : Screen
}

class CalcModel(application: Application) : AndroidViewModel(application) {
    val store = (application as App).store
    var tab by mutableStateOf(Tab.entries.firstOrNull { it.id == store.settings.start } ?: Tab.CALC); private set
    var screen by mutableStateOf<Screen?>(null); private set
    var message by mutableStateOf<Message?>(null)
    var selected by mutableStateOf<Set<String>>(emptySet())
    val format get() = store.settings.let { Format(it.comma, it.digits) }

    /** Von einer Kachel aus. */
    fun jump(t: Tab) { screen = null; show(t) }
    fun show(t: Tab) { tab = t; selected = emptySet(); if (t == Tab.MONEY) freshRates() }
    fun open(s: Screen) { screen = s; selected = emptySet() }
    fun back() {
        when (val s = screen) {
            null -> selected = emptySet()
            is Screen.Edit -> { leave(s); if (s.draft != s.first) message = Message("Changes discarded", "Continue") { screen = s } }
            else -> screen = null
        }
    }
    private fun leave(s: Screen.Edit) { screen = formulas.firstOrNull { it.id == s.first.id }?.let(::use) }

    private fun undoable(text: String, work: () -> Unit) {
        val b = store.data
        work()
        selected = emptySet()
        message = Message(text) { store.change { it.copy(history = b.history, own = b.own, stars = b.stars, filled = b.filled, currencies = b.currencies, rates = b.rates) } }
    }

    private val clip = application.getSystemService(ClipboardManager::class.java)
    fun copy(text: String) {
        clip.setPrimaryClip(ClipData.newPlainText("Result", text))
        selected = emptySet()
        // Neuere Androids zeigen das Kopierte selbst an
        if (Build.VERSION.SDK_INT < 33) message = Message("Copied")
    }
    private fun pasted(): BigDecimal? = typed(clip.primaryClip?.getItemAt(0)?.coerceToText(getApplication())?.toString()?.take(200).orEmpty().filter { it.isDigit() || it in ".,+-−*/×÷()% " }, store.settings.comma).also { if (it == null) message = Message("There is no number to paste") }

    // Rechner

    var input by mutableStateOf(Input())
    var problem by mutableStateOf<String?>(null); private set
    var inverse by mutableStateOf(false)
    private var carry: Carry? = null
    val preview get() = if (input.done) null else input.preview(store.settings.degrees, carry)

    fun type(k: String) { input = input.type(k); problem = null }
    fun erase() { input = input.erase(); problem = null }
    fun move(to: Int) { input = input.move(to); problem = null }
    fun clear() { input = Input(); problem = null; carry = null }
    fun put(v: BigDecimal) {
        val shown = format.plain(v)
        if (input.done || input.text.isEmpty()) { carry = Carry(shown, v); input = Input(shown, done = true) }
        else input = if (v.signum() < 0) input.type("(").let { it.copy(text = it.text.substring(0, it.cursor) + shown + ")" + it.text.substring(it.cursor), cursor = it.cursor + shown.length + 1) } else input.copy(text = input.text.substring(0, input.cursor) + shown + input.text.substring(input.cursor), cursor = input.cursor + shown.length)
        problem = null
    }
    fun paste() { pasted()?.let(::put) }
    fun equals() {
        if (input.done || input.text.isEmpty()) return
        val text = input.text
        runCatching { evaluate(text, store.settings.degrees, carry) }.onSuccess { v ->
            val shown = format.plain(v)
            carry = Carry(shown, v)
            input = Input(shown, done = true)
            // Eine blanke Zahl ist keine Rechnung
            if (text.any { !it.isDigit() && it != '.' }) store.change { d -> d.copy(history = (d.history + Entry(maxOf(System.currentTimeMillis(), (d.history.lastOrNull()?.id ?: 0) + 1), text, shown)).takeLast(MAX_HISTORY)) }
        }.onFailure { problem = (it as? CalcError)?.message ?: "Can't be calculated" }
    }
    fun entries(ids: Set<String>) = store.data.history.filter { "${it.id}" in ids }
    fun reuse(e: Entry) { selected = emptySet(); carry = null; input = Input(e.text); problem = null }
    fun deleteHistory(ids: Set<String>) = undoable(plural(ids.size, "calculation") + " deleted") { store.change { d -> d.copy(history = d.history.filter { "${it.id}" !in ids }) } }

    // Formeln

    val formulas get() = LIBRARY + store.data.own
    fun use(f: Formula): Screen.Use {
        val find = filled(f).find
        return Screen.Use(f.id, f.quantities.first { it.symbol != find }.symbol)
    }
    fun filled(f: Formula): Filled {
        val s = store.data.filled[f.id]
        val names = f.quantities.map { it.symbol }
        val find = s?.find?.takeIf { it in names && f.equation.solve(it) != null } ?: f.usual.takeIf { it in names } ?: names.firstOrNull { n -> f.quantity(n).start.isEmpty() && f.equation.solve(n) != null } ?: names.firstOrNull { f.equation.solve(it) != null } ?: names.first()
        return Filled(find, f.quantities.associate { it.symbol to (s?.values?.get(it.symbol) ?: it.start) }, f.quantities.associate { q -> q.symbol to (s?.units?.get(q.symbol)?.takeIf { it in units(q.unit) } ?: q.unit) })
    }
    fun fill(f: Formula, work: (Filled) -> Filled) = store.change { it.copy(filled = it.filled + (f.id to work(filled(f)))) }
    fun value(text: String): BigDecimal? = if (text.isEmpty()) null else runCatching { Parser(text).all().eval() }.getOrNull()
    fun answer(f: Formula, s: Filled): Result<Answer> = runCatching { f.answer(s.find, s.values.mapNotNull { (k, v) -> value(v)?.let { k to it } }.toMap(), s.units) }
    fun find(f: Formula, symbol: String, on: Screen.Use) {
        val s = filled(f)
        if (symbol == s.find) return
        if (f.equation.solve(symbol) == null) { message = Message("$symbol appears more than once, so it can't be isolated"); return }
        // Das bisherige Ergebnis bleibt als Wert stehen
        val old = answer(f, s).getOrNull()?.value?.let(format::plain)
        fill(f) { it.copy(find = symbol, values = if (old != null) it.values + (s.find to old) else it.values) }
        if (on.active == symbol) on.active = f.quantities.first { it.symbol != symbol }.symbol
        on.fresh = true
    }
    fun formulaKey(f: Formula, on: Screen.Use, k: String) {
        val now = filled(f).values[on.active].orEmpty()
        val next = when { k == "erase" -> Input(now).erase(); k == "clear" -> Input(); else -> Input(now, done = on.fresh).type(k) }
        on.fresh = false
        fill(f) { it.copy(values = it.values + (on.active to next.text)) }
    }
    fun next(f: Formula, on: Screen.Use) {
        val find = filled(f).find
        val list = f.quantities.map { it.symbol }.filter { it != find }
        on.active = list[(list.indexOf(on.active) + 1) % list.size]; on.fresh = true
    }
    fun star(ids: Set<String>, on: Boolean) = undoable(if (on) "Added to favorites" else "Removed from favorites") { store.change { it.copy(stars = if (on) it.stars + ids else it.stars - ids) } }
    fun clearFormula(f: Formula) = undoable("Values cleared") { store.change { it.copy(filled = it.filled + (f.id to filled(f).let { s -> s.copy(values = s.values.mapValues { "" }) })) } }
    fun newFormula() = open(Screen.Edit(Formula(UUID.randomUUID().toString(), "", "", "", emptyList(), own = true), true))
    fun duplicate(f: Formula) = open(Screen.Edit(f.copy(id = UUID.randomUUID().toString(), name = "${f.name} (copy)", group = "", own = true), true))
    fun save(s: Screen.Edit) {
        val f = s.draft
        val names = runCatching { equation(f.text).names }.getOrElse { message = Message(it.message ?: "This is not a formula"); return }
        val done = f.copy(name = f.name.trim().ifEmpty { f.text.trim() }, text = f.text.trim(), note = f.note.trim(), quantities = names.map { n -> f.quantity(n).run { copy(name = name.trim(), unit = unit.trim(), start = typed(start, store.settings.comma)?.let { Format(false).plain(it) }.orEmpty()) } })
        undoable("Formula saved") { store.change { d -> d.copy(own = if (d.own.any { it.id == done.id }) d.own.map { if (it.id == done.id) done else it } else d.own + done) } }
        screen = use(done)
    }
    fun deleteFormulas(ids: Set<String>) {
        val own = store.data.own.filter { it.id in ids }.map { it.id }.toSet()
        screen = null
        if (own.isEmpty()) { selected = emptySet(); message = Message("Built-in formulas can't be deleted"); return }
        undoable(plural(own.size, "formula") + " deleted") { store.change { d -> d.copy(own = d.own.filter { it.id !in own }, stars = d.stars - own, filled = d.filled - own) } }
    }

    // Währungen

    var from by mutableStateOf(store.data.currencies.firstOrNull { it != store.settings.home } ?: "USD"); private set
    var amount by mutableStateOf(Input("100", done = true)); private set
    val sum: BigDecimal? get() = value(amount.text) ?: amount.preview(true)
    fun pick(code: String) {
        if (code == from) { amount = amount.copy(done = true); return }
        // Der angezeigte Betrag bleibt stehen, die nächste Ziffer beginnt neu
        val v = worth(code)
        from = code
        amount = Input(v?.let { format.plain(it, places(it, Currencies.of(code).places)).trimDecimals() }.orEmpty(), done = true)
    }
    private fun String.trimDecimals() = if ('.' in this) trimEnd('0').trimEnd('.') else this
    fun worth(code: String): BigDecimal? = sum?.let { convert(it, from, code, store.rates, store.data.rates) }
    fun moneyKey(k: String) { amount = when (k) { "erase" -> amount.erase(); "clear" -> Input(); else -> amount.type(k) } }
    fun pasteMoney() { pasted()?.let { amount = Input(Format(false).plain(it), done = true) } }
    fun freshRates(force: Boolean = false) {
        if (!force && tab != Tab.MONEY) return
        viewModelScope.launch { val e = store.update(force); if (e != null) message = Message(e) else if (force) message = Message("Rates updated") }
    }
    fun addMoney(code: String) {
        screen = null
        if (code in store.data.currencies) message = Message("$code is already there") else undoable("$code added") { store.change { it.copy(currencies = it.currencies + code) } }
    }
    fun removeMoney(ids: Set<String>) {
        val left = store.data.currencies - ids
        if (left.isEmpty()) { message = Message("Keep at least one currency"); return }
        undoable(if (ids.size == 1) "${ids.first()} removed" else "${ids.size} currencies removed") { store.change { it.copy(currencies = left) } }
        if (from in ids) pick(left.first())
    }
    fun moneyUp(ids: Set<String>) = undoable("Moved to the top") { store.change { d -> d.copy(currencies = d.currencies.filter { it in ids } + d.currencies.filter { it !in ids }) } }
    fun ownRate(code: String, value: BigDecimal?) = undoable(if (value == null) "Using the official rate again" else "Own rate saved") {
        store.change { d -> d.copy(rates = if (value == null) d.rates - code else d.rates + (code to OwnRate(d.settings.home, value))) }
    }

    fun restore(uri: Uri) { viewModelScope.launch { val before = store.data; message = runCatching { store.restore(uri) }.fold({ Message(it) { store.change { before } } }, { Message(it.message ?: "This file can't be read") }) } }
}
