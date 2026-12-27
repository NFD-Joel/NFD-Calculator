package com.xaytag.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xaytag.app.R
import com.xaytag.app.core.Input

@Composable
fun CalcTab(model: CalcModel) {
    val s = model.store.settings
    Split(5, if (s.scientific) 2 else 0, 64.dp, header = {
        MainHeader(model, "Calculator", if (s.degrees) "Angles in degrees" else "Angles in radians") {
            IconButton(model::paste) { Icon(painterResource(R.drawable.paste), "Paste") }
            IconButton({ val v = model.preview; if (v != null) model.copy(model.format.show(v)) else if (model.input.text.isNotEmpty()) model.copy(model.format.dress(model.input.text)) }) { Icon(painterResource(R.drawable.copy), "Copy result") }
        }
    }, top = {
            History(model, Modifier.weight(1f))
            Display(model)
        }) { big, small -> CalcKeys(model, big, small) }
}

@Composable
private fun History(model: CalcModel, modifier: Modifier) {
    val list = model.store.data.history
    val ids = remember(list) { list.map { "${it.id}" } }
    val state = rememberLazyListState()
    LaunchedEffect(list.size) { if (list.isNotEmpty()) state.scrollToItem(list.lastIndex) }
    val f = model.format
    if (list.isEmpty()) Box(modifier.fillMaxWidth(), Alignment.Center) { if (model.input.text.isEmpty()) Hint("Your calculations stay here.\nTap one to use its result again.") }
    else LazyColumn(modifier.fillMaxWidth().dragSelect(state, ids, model.selected, { at -> state.indexAt(at)?.let(ids::getOrNull) }) { model.selected = it }, state, PaddingValues(12.dp, 0.dp), verticalArrangement = Arrangement.Bottom) {
        items(list, { it.id }) { e ->
            val id = "${e.id}"; val on = id in model.selected
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (on) Modifier.background(rowColor(true)) else Modifier)
                    .selectable({ if (model.selected.isNotEmpty()) model.selected = if (on) model.selected - id else model.selected + id else model.value(e.result.replace('−', '-'))?.let(model::put) }) { model.selected += id }.padding(12.dp, 6.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(f.dress(e.text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.merge(DIGITS), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                Text("= " + f.dress(e.result), style = MaterialTheme.typography.titleMedium.merge(DIGITS), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Display(model: CalcModel) {
    val colors = MaterialTheme.colorScheme
    val input = model.input
    val (text, map) = remember(input.text, model.store.settings.comma) { model.format.lay(input.text) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(input) { if (input.cursor == input.text.length) scroll.animateScrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxWidth().padding(22.dp, 6.dp, 22.dp, 8.dp), horizontalAlignment = Alignment.End) {
        val size = when { text.length <= 12 -> 50; text.length <= 18 -> 38; else -> 28 }
        Box(Modifier.heightIn(max = 116.dp).verticalScroll(scroll)) {
            Text(
                text.ifEmpty { "0" },
                Modifier.fillMaxWidth().semantics { contentDescription = "Display ${text.ifEmpty { "0" }}" }
                    .pointerInput(map) { detectTapGestures { at -> layout?.let { l -> if (input.text.isNotEmpty()) model.move(map[l.getOffsetForPosition(at).coerceIn(0, map.lastIndex)]) } } }
                    .drawWithContent {
                        drawContent()
                        // Die Marke nur zeigen, wenn sie nicht am Ende steht
                        val l = layout
                        if (l != null && input.cursor < input.text.length && l.layoutInput.text.text == text) {
                            val r = l.getCursorRect(map.indexOfFirst { it >= input.cursor }.coerceIn(0, text.length))
                            drawRect(colors.primary, Offset(r.left - 1.dp.toPx(), r.top + r.height * 0.12f), Size(2.5.dp.toPx(), r.height * 0.76f))
                        }
                    },
                color = if (text.isEmpty()) colors.outline else colors.onSurface, fontSize = size.sp, lineHeight = (size * 1.16f).sp, fontWeight = if (input.done) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.End, style = DIGITS, onTextLayout = { layout = it },
            )
        }
        val p = model.problem
        Text(p ?: model.preview?.let { "= " + model.format.show(it) } ?: "", Modifier.heightIn(min = 30.dp), color = if (p != null) colors.error else colors.onSurfaceVariant, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = DIGITS)
    }
}

@Composable
private fun CalcKeys(model: CalcModel, big: androidx.compose.ui.unit.Dp, small: androidx.compose.ui.unit.Dp) {
    val s = model.store.settings
    fun n(k: String) = Key(k) { model.type(k) }
    fun o(k: String, name: String, label: String = k) = Key(label, Look.OPERATOR, name = name) { model.type(k) }
    fun f(label: String, k: String, name: String = label) = Key(label, Look.SMALL, name = name) { model.type(k) }
    val inv = model.inverse
    Keys(
        (if (!s.scientific) emptyList() else listOf(
            listOf(
                Key(if (s.degrees) "deg" else "rad", Look.SMALL, name = "Angle unit") { model.store.set { it.copy(degrees = !it.degrees) } },
                if (inv) f("sin⁻¹", "asin(") else f("sin", "sin("), if (inv) f("cos⁻¹", "acos(") else f("cos", "cos("), if (inv) f("tan⁻¹", "atan(") else f("tan", "tan("), if (inv) f("n!", "!", "Factorial") else f("xʸ", "^", "Power"),
            ),
            listOf(
                Key(if (inv) "1st" else "2nd", Look.SMALL, name = "More functions") { model.inverse = !inv },
                if (inv) f("eˣ", "e^(") else f("ln", "ln("), if (inv) f("10ˣ", "10^(") else f("log", "log("), if (inv) f("x²", "²", "Squared") else f("√", "√", "Square root"), if (inv) f("e", "e") else f("π", "π", "Pi"),
            ),
        )) + listOf(
            listOf(Key("C", Look.OPERATOR, name = "Clear") { model.clear() }, o("()", "Brackets", "( )"), o("%", "Percent"), o("÷", "Divide")),
            listOf(n("7"), n("8"), n("9"), o("×", "Times")), listOf(n("4"), n("5"), n("6"), o("−", "Minus")), listOf(n("1"), n("2"), n("3"), o("+", "Plus")),
            listOf(n("0"), Key("${model.format.point}", name = "Point") { model.type(".") }, Key("", icon = R.drawable.erase, name = "Erase", onLong = model::clear) { model.erase() }, Key("=", Look.MAIN, name = "Equals") { model.equals() }),
        ), big, small,
    )
}
