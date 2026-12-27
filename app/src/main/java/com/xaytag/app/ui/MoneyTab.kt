package com.xaytag.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xaytag.app.R
import com.xaytag.app.core.*
import com.xaytag.app.data.Currencies
import com.xaytag.app.data.Money
import com.xaytag.app.data.plural
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

@Composable
fun MoneyTab(model: CalcModel) {
    val colors = MaterialTheme.colorScheme
    val store = model.store
    val f = model.format
    val list = store.data.currencies
    val state = rememberLazyListState()
    val rates = store.rates
    Split(4, 0, 58.dp, header = {
        MainHeader(model, "Currency", when {
            store.loading -> "Loading rates…"
            rates == null -> "No rates yet"
            else -> "Rates of ${rates.day.format(DAY)}" + ChronoUnit.DAYS.between(rates.day, LocalDate.now()).toInt().let { if (it > 2) ", ${plural(it, "day")} old" else "" }
        }) {
            IconButton(model::pasteMoney) { Icon(painterResource(R.drawable.paste), "Paste") }
            IconButton({ model.freshRates(true) }, enabled = !store.loading) { Icon(painterResource(R.drawable.refresh), "Update rates") }
        }
    }, top = {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().dragSelect(state, list, model.selected, { at -> state.indexAt(at)?.let(list::getOrNull) }) { model.selected = it }, state, PaddingValues(12.dp, 0.dp, 12.dp, 8.dp)) {
                items(list, { it }) { code ->
                    val m = Currencies.of(code)
                    val here = code == model.from; val on = code in model.selected
                    val v = model.worth(code)
                    val shown = if (here) f.dress(model.amount.text).ifEmpty { "0" } else if (model.amount.text.isEmpty()) "0" else v?.let { f.show(it, places(it, m.places)) } ?: "–"
                    Row(
                        Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(rowColor(on)).then(if (here) Modifier.border(2.dp, colors.primary, RoundedCornerShape(18.dp)) else Modifier)
                            .selectable({ if (model.selected.isNotEmpty()) model.selected = if (on) model.selected - code else model.selected + code else model.pick(code) }) { model.selected += code }.semantics { selected = on || here }.heightIn(min = 66.dp).padding(16.dp, 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(code, style = MaterialTheme.typography.titleMedium)
                            val own = store.data.rates[code]
                            Text(if (own != null) "Own rate: ${f.show(own.value)} ${own.base}" else m.name, color = if (own != null) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End) {
                            Text(shown, Modifier.semantics { contentDescription = "$shown $code" }, color = if (here && model.amount.done) colors.primary else colors.onSurface, fontSize = if (shown.length > 13) 19.sp else 25.sp, fontWeight = FontWeight.Bold, style = DIGITS, maxLines = 1)
                            if (!here) convert(BigDecimal.ONE, model.from, code, rates, store.data.rates)?.let { one ->
                                // Beim Guaraní andersherum, 0,000138 sagt niemandem etwas
                                val back = one < BigDecimal("0.01")
                                val r = if (back) convert(BigDecimal.ONE, code, model.from, rates, store.data.rates)!! else one
                                Text("1 ${if (back) code else model.from} = ${Format(store.settings.comma, 6).show(r)} ${if (back) model.from else code}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.merge(DIGITS), maxLines = 1)
                            }
                        }
                    }
                }
                item(key = "+") { Card { Line(R.drawable.plus, "Add currency", onClick = { model.open(Screen.AddMoney) }) } }
                item(key = "?") { Text(if (rates == null && !store.loading) "Rates are loaded once from the internet, then everything works offline. With your own rate you can convert without them." else "Official middle rates. A bank or exchange office gives a bit less. Hold a currency to enter your own rate.", Modifier.padding(8.dp, 10.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
        }) { big, _ ->
            NumberKeys(f.point, big, Key("+", Look.OPERATOR, name = "Plus") { model.moneyKey("+") }, model::moneyKey)
        }
}

@Composable
fun AddMoneyScreen(model: CalcModel) {
    var query by remember { mutableStateOf("") }
    val found by produceState(emptyList<Money>(), query) { value = withContext(Dispatchers.Default) { Currencies.search(query) } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader("Add currency", null, model::back)
        Card(Modifier.padding(12.dp, 0.dp, 12.dp, 10.dp)) { TextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Currency or country") }, singleLine = true, textStyle = MaterialTheme.typography.titleMedium, colors = plainField()) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 24.dp)) {
            items(found, { it.code }) { m ->
                Row(Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerLow).clickable { model.addMoney(m.code) }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium)
                        Text(m.countries, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (m.code in model.store.data.currencies) Icon(painterResource(R.drawable.check), "Added", Modifier.padding(horizontal = 8.dp).size(20.dp), tint = colors.primary)
                    Text(m.code, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun OwnRateDialog(model: CalcModel, code: String, onDismiss: () -> Unit) {
    val s = model.store.settings
    val f = model.format
    val old = model.store.data.rates[code]
    val official = convert(BigDecimal.ONE, code, s.home, model.store.rates, emptyMap())
    val start = (if (old?.base == s.home) old.value else official)?.let { Format(s.comma, 6).plain(it).replace('.', f.point) }.orEmpty()
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val value = typed(text.text, s.comma)?.takeIf { it.signum() > 0 }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismiss, title = { Text("What does 1 $code cost?") },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, suffix = { Text(s.home) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text(if (value == null) "Enter a number" else "1 $code = ${f.show(value)} ${s.home}") },
                )
                if (official != null) Text("Official: ${Format(s.comma, 6).show(official)} ${s.home}", Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton({ onDismiss(); model.ownRate(code, value) }, enabled = value != null) { Text("Save") } },
        dismissButton = { Row { if (old != null) TextButton({ onDismiss(); model.ownRate(code, null) }) { Text("Use official") }; TextButton(onDismiss) { Text("Cancel") } } },
    )
}
