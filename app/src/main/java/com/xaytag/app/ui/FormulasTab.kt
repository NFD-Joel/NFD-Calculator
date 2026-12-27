package com.xaytag.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xaytag.app.R
import com.xaytag.app.core.*

private sealed interface Row1 { class Title(val text: String) : Row1; class Item(val f: Formula, val key: String) : Row1 }

@Composable
fun FormulasTab(model: CalcModel) {
    val d = model.store.data
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val rows = remember(d.own, d.stars, query) {
        val t = query.trim().lowercase()
        val all = LIBRARY + d.own
        val found = if (t.isEmpty()) all else all.filter { f -> listOf(f.name, f.group, f.text).any { it.lowercase().contains(t) } || f.quantities.any { it.name.lowercase().contains(t) } }
        buildList {
            fun part(title: String, list: List<Formula>) { if (list.isNotEmpty()) { add(Row1.Title(title)); list.forEach { add(Row1.Item(it, "$title/${it.id}")) } } }
            part("Favorites", found.filter { it.id in d.stars }); part("My formulas", found.filter { it.own && it.id !in d.stars })
            GROUPS.forEach { g -> part(g, found.filter { it.group == g && !it.own && it.id !in d.stars }) }
        }
    }
    val ids = rows.mapNotNull { (it as? Row1.Item)?.f?.id }
    val state = rememberLazyListState()
    // Kommt oben etwas dazu, bliebe es sonst über dem Rand versteckt
    LaunchedEffect(query) { state.scrollToItem(0) }
    LaunchedEffect(d.own, d.stars) { if (state.firstVisibleItemIndex <= 4) state.scrollToItem(0) }
    Box(Modifier.fillMaxSize()) {
        Column {
            MainHeader(model, "Formulas", "Enter what you know, get the rest")
            Card(Modifier.padding(12.dp, 0.dp, 12.dp, 6.dp)) {
                TextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search formulas") }, leadingIcon = { Icon(painterResource(R.drawable.search), null) }, singleLine = true, colors = plainField(),
                    trailingIcon = if (query.isEmpty()) null else ({ IconButton({ query = "" }) { Icon(painterResource(R.drawable.close), "Clear search") } }))
            }
            LazyColumn(Modifier.weight(1f).dragSelect(state, ids, model.selected, { at -> state.indexAt(at)?.let { (rows.getOrNull(it) as? Row1.Item)?.f?.id } }) { model.selected = it }, state, PaddingValues(12.dp, 0.dp, 12.dp, 92.dp)) {
                itemsIndexed(rows, { _, r -> when (r) { is Row1.Title -> "t:${r.text}"; is Row1.Item -> r.key } }) { _, r ->
                    when (r) {
                        is Row1.Title -> SectionTitle(r.text)
                        is Row1.Item -> {
                            val id = r.f.id; val on = id in model.selected
                            Row(
                                Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(rowColor(on))
                                    .selectable({ if (model.selected.isNotEmpty()) model.selected = if (on) model.selected - id else model.selected + id else model.open(model.use(r.f)) }) { model.selected += id }.semantics { selected = on }.padding(16.dp, 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.f.name, style = MaterialTheme.typography.titleMedium)
                                    Text(model.format.dress(r.f.text), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (id in d.stars) Icon(painterResource(R.drawable.star), "Favorite", Modifier.size(20.dp), tint = colors.primary)
                            }
                        }
                    }
                }
                if (rows.isEmpty()) item { Hint("Nothing found. You can add your own formula with the plus.", Modifier.fillMaxWidth().padding(24.dp)) }
            }
        }
        if (model.selected.isEmpty()) Plus("New formula", Modifier.align(Alignment.BottomEnd)) { model.newFormula() }
    }
}

@Composable
fun UseScreen(model: CalcModel, on: Screen.Use) {
    val f = model.formulas.firstOrNull { it.id == on.id } ?: return LaunchedEffect(Unit) { model.back() }
    val colors = MaterialTheme.colorScheme
    val s = model.filled(f)
    val form = model.format
    val answer = model.answer(f, s)
    var unit by remember { mutableStateOf<Quantity?>(null) }
    val list = rememberLazyListState()
    // Die Zeile, in die man tippt, soll zu sehen sein
    LaunchedEffect(on.active, s.find) {
        val n = 2 + f.quantities.filter { it.symbol != s.find }.indexOfFirst { it.symbol == on.active }
        val seen = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == n }
        if (list.layoutInfo.totalItemsCount > 0 && (seen == null || seen.offset < 0 || seen.offset + seen.size > list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding)) list.animateScrollToItem((n - 1).coerceAtLeast(0))
    }
    val star = f.id in model.store.data.stars
    if (on.active == s.find || f.quantities.none { it.symbol == on.active }) on.active = f.quantities.first { it.symbol != s.find }.symbol
    Column(Modifier.fillMaxSize()) {
        Split(4, 0, 54.dp, Modifier.weight(1f), header = { BackHeader(f.name, form.dress(f.text), model::back) {
            IconButton({ model.star(setOf(f.id), !star) }) { Icon(painterResource(R.drawable.star), if (star) "Remove from favorites" else "Add to favorites", tint = if (star) colors.primary else colors.onSurfaceVariant) }
        }
        }, top = {
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 8.dp)) {
                item {
                    val q = f.quantity(s.find)
                    Card {
                        Row(Modifier.padding(16.dp, 12.dp, 10.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val v = answer.getOrNull()
                                Text(if (q.name.isEmpty()) q.symbol else "${q.symbol} · ${q.name}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                if (v != null) {
                                    val t = form.show(v.value)
                                    Text(t, Modifier.semantics { contentDescription = "Result $t" }, color = colors.primary, fontSize = if (t.length > 11) 28.sp else 38.sp, fontWeight = FontWeight.Bold, style = DIGITS, maxLines = 1)
                                } else Text(answer.exceptionOrNull()?.message ?: "Not possible", color = colors.onSurface, style = MaterialTheme.typography.titleLarge)
                                Text(form.dress(v?.steps ?: f.equation.solve(s.find)?.let { "${s.find} = ${it.text()}" }.orEmpty()), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                if (v != null && q.unit == "mm²" && f.group == "Cables" && v.value.signum() > 0) Text(nextSize(v.value)?.let { "Next standard size: ${form.show(it)} mm²" } ?: "Larger than the usual sizes", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
                            }
                            UnitButton(q, s) { unit = q }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Text("Find", Modifier.padding(8.dp, 0.dp, 4.dp, 0.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                        f.quantities.forEach { q -> Soft(q.symbol, Modifier.semantics { contentDescription = "Find ${q.symbol}"; selected = q.symbol == s.find }, q.symbol == s.find) { model.find(f, q.symbol, on) } }
                    }
                }
                val open = f.quantities.filter { it.symbol != s.find }
                itemsIndexed(open, { _, q -> q.symbol }) { _, q ->
                    val here = q.symbol == on.active
                    Row(
                        Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerLow).then(if (here) Modifier.border(2.dp, colors.primary, RoundedCornerShape(18.dp)) else Modifier)
                            .clickable { on.active = q.symbol; on.fresh = true }.semantics { selected = here }.heightIn(min = 62.dp).padding(16.dp, 6.dp, 10.dp, 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(q.symbol, style = MaterialTheme.typography.titleMedium)
                            if (q.name.isNotEmpty()) Text(form.dress(q.name), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        val t = s.values[q.symbol].orEmpty()
                        Text(form.dress(t).ifEmpty { "–" }, Modifier.padding(horizontal = 10.dp).semantics { contentDescription = "${q.symbol} is ${form.dress(t)}" }, color = if (t.isEmpty()) colors.outline else if (here && on.fresh) colors.primary else colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, style = DIGITS, maxLines = 1)
                        UnitButton(q, s) { unit = q }
                    }
                }
                if (f.note.isNotEmpty()) item { Text(f.note, Modifier.padding(8.dp, 6.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
        }) { big, _ -> NumberKeys(form.point, big, Key("Next", Look.MAIN) { model.next(f, on) }) { model.formulaKey(f, on, it) } }
        Actions {
            val v = answer.getOrNull()?.value
            Action(R.drawable.copy, "Copy", if (v == null) colors.outline else colors.onSurface) { if (v != null) model.copy("${form.show(v)} ${s.units[s.find].orEmpty()}".trim()) }
            Action(R.drawable.calc, "Calculator", if (v == null) colors.outline else colors.onSurface) { if (v != null) { model.put(v); model.back(); model.show(Tab.CALC) } }
            Action(R.drawable.close, "Clear") { model.clearFormula(f) }
            if (f.own) { Action(R.drawable.edit, "Edit") { model.open(Screen.Edit(f, false)) }; Action(R.drawable.trash, "Delete", colors.error) { model.deleteFormulas(setOf(f.id)) } }
            else Action(R.drawable.edit, "Customize") { model.duplicate(f) }
        }
    }
    unit?.let { q -> Choice("Unit of ${q.symbol}", units(q.unit).map { it to it }, s.units[q.symbol], { unit = null }) { u -> model.fill(f) { it.copy(units = it.units + (q.symbol to u)) } } }
}

@Composable
private fun UnitButton(q: Quantity, s: Filled, onClick: () -> Unit) {
    val now = s.units[q.symbol].orEmpty()
    if (units(q.unit).size > 1) Soft(now, Modifier.semantics { contentDescription = "Unit of ${q.symbol}: $now" }, onClick = onClick)
    else if (now.isNotEmpty()) Text(now, Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun EditScreen(model: CalcModel, s: Screen.Edit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var text by remember(s) { mutableStateOf(TextFieldValue(s.draft.text, TextRange(s.draft.text.length))) }
    val found = remember(s.draft.text) { runCatching { equation(s.draft.text) } }
    fun set(t: TextFieldValue) { text = t; s.draft = s.draft.copy(text = t.text) }
    fun set(symbol: String, work: (Quantity) -> Quantity) { s.draft = s.draft.copy(quantities = s.draft.quantities.filter { it.symbol != symbol } + work(s.draft.quantity(symbol))) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(if (s.new) "New formula" else "Edit formula", null, model::back) { TextButton({ focus.clearFocus(); model.save(s) }) { Text("Save") } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp)) {
            item {
                Card {
                    TextField(s.draft.name, { s.draft = s.draft.copy(name = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), colors = plainField())
                    TextField(text, ::set, Modifier.fillMaxWidth(), label = { Text("Formula") }, placeholder = { Text("U = R × I") }, textStyle = MaterialTheme.typography.titleLarge, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), colors = plainField())
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp, 2.dp, 12.dp, 12.dp), Arrangement.spacedBy(6.dp)) {
                        listOf("=", "+", "−", "×", "÷", "²", "^", "√", "(", ")", "π").forEach { k -> Soft(k, Modifier.semantics { contentDescription = "Insert $k" }) { val r = text.selection; set(TextFieldValue(text.text.replaceRange(r.min, r.max, k), TextRange(r.min + 1))) } }
                    }
                }
            }
            item { Text(if (s.draft.text.isBlank()) "Letters are the quantities, for example P = U × I. Then you can find any of them. sin, cos, tan, ln, log and sqrt work too." else found.exceptionOrNull()?.message ?: "Reads as ${model.format.dress(found.getOrThrow().text())}", Modifier.padding(8.dp, 10.dp), color = if (s.draft.text.isNotBlank() && found.isFailure) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            val e = found.getOrNull()
            if (e != null) {
                item { SectionTitle("Quantities") }
                itemsIndexed(e.names, { _, n -> n }) { _, n ->
                    val q = s.draft.quantity(n)
                    Card(Modifier.padding(bottom = 6.dp)) {
                        Text(if (e.solve(n) == null) "$n (appears more than once, can't be found)" else n, Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
                        TextField(q.name, { t -> set(n) { it.copy(name = t.take(100)) } }, Modifier.fillMaxWidth(), label = { Text("What it is") }, singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), colors = plainField())
                        Row {
                            TextField(q.unit, { t -> set(n) { it.copy(unit = t.take(20)) } }, Modifier.weight(1f), label = { Text("Unit") }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), colors = plainField())
                            TextField(q.start, { t -> set(n) { it.copy(start = t.take(30)) } }, Modifier.weight(1f), label = { Text("Usual value") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next), colors = plainField())
                        }
                    }
                }
                item { Text("Units like V, A, W, Ω, mm, m, h or kg can be switched later, for example from W to kW. The formula counts in the unit given here.", Modifier.padding(8.dp, 4.dp, 8.dp, 10.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
            item { Card { TextField(s.draft.note, { s.draft = s.draft.copy(note = it.take(1000)) }, Modifier.fillMaxWidth(), label = { Text("Note") }, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), colors = plainField()) } }
        }
    }
}
