package com.xaytag.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val DIGITS = TextStyle(fontFeatureSettings = "tnum")

enum class Look { NUMBER, OPERATOR, SMALL, MAIN }
class Key(val label: String, val look: Look = Look.NUMBER, val icon: Int? = null, val name: String = label, val onLong: (() -> Unit)? = null, val onClick: () -> Unit)

/** Teilt den Platz: hochkant Tasten unten, quer Tasten rechts. [rows] ist die Zahl der großen Reihen, [small] die der flachen. */
@Composable
fun Split(rows: Int, small: Int, highest: Dp, modifier: Modifier = Modifier, header: @Composable () -> Unit, top: @Composable ColumnScope.() -> Unit, keys: @Composable (big: Dp, small: Dp) -> Unit) = BoxWithConstraints(modifier.fillMaxSize()) {
    val gaps = (rows + small) * 6
    if (maxWidth > maxHeight) {
        val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val h = (maxHeight - bar - 14.dp - gaps.dp) / (rows + small * 0.72f)
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) { header(); top() }
            Box(Modifier.weight(1f).fillMaxHeight().padding(top = bar), Alignment.BottomCenter) { minOf(h, highest).let { keys(it, it * 0.72f) } }
        }
    } else {
        val h = minOf(highest, (maxHeight * 0.56f - gaps.dp) / (rows + small * 0.72f))
        Column(Modifier.fillMaxSize()) {
            header()
            Column(Modifier.weight(1f).fillMaxWidth(), content = top)
            keys(h, h * 0.72f)
        }
    }
}

@Composable
fun Keys(rows: List<List<Key>>, big: Dp, small: Dp) = Column(Modifier.fillMaxWidth().padding(10.dp, 6.dp, 10.dp, 6.dp), Arrangement.spacedBy(6.dp)) {
    rows.forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { row.forEach { KeyView(it, if (it.look == Look.SMALL) small else big, Modifier.weight(1f)) } } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyView(k: Key, height: Dp, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val touch = LocalTouch.current
    fun feel() { if (touch) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    val fill = when (k.look) { Look.NUMBER -> c.surfaceContainerLow; Look.OPERATOR -> c.secondaryContainer; Look.SMALL -> c.background; Look.MAIN -> c.primaryContainer }
    val ink = when (k.look) { Look.MAIN -> c.onPrimaryContainer; Look.SMALL -> c.onSurfaceVariant; else -> c.onSurface }
    Box(
        modifier.height(height).clip(RoundedCornerShape(if (k.look == Look.SMALL) 14.dp else 20.dp)).background(fill)
            .combinedClickable(role = Role.Button, onLongClick = k.onLong?.let { { feel(); it() } }) { feel(); k.onClick() }.semantics { contentDescription = k.name },
        Alignment.Center,
    ) {
        if (k.icon != null) Icon(painterResource(k.icon), null, Modifier.size(minOf(26.dp, height * 0.55f)), tint = ink)
        else Text(k.label, Modifier.clearAndSetSemantics {}, color = ink, fontSize = minOf(if (k.look == Look.SMALL) 17f else if (k.label.length > 2) 18f else 26f, height.value * 0.5f).sp, lineHeight = 1.1.em, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Tasten für eine einzelne Zahl, in Formeln und Währungen. */
@Composable
fun NumberKeys(point: Char, big: Dp, last: Key, type: (String) -> Unit) {
    fun n(s: String) = Key(s) { type(s) }
    fun o(s: String, name: String) = Key(s, Look.OPERATOR, name = name) { type(s) }
    Keys(
        listOf(
            listOf(n("7"), n("8"), n("9"), o("÷", "Divide")), listOf(n("4"), n("5"), n("6"), o("×", "Times")), listOf(n("1"), n("2"), n("3"), o("−", "Minus")),
            listOf(n("0"), Key("$point", name = "Point") { type(".") }, Key("", icon = com.xaytag.app.R.drawable.erase, name = "Erase", onLong = { type("clear") }) { type("erase") }, last),
        ), big, big,
    )
}
