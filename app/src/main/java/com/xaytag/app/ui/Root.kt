package com.xaytag.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xaytag.app.R

/** Soll das Handy beim Tippen kurz antworten? */
val LocalTouch = staticCompositionLocalOf { true }

@Composable
fun Root(model: CalcModel) {
    val snack = remember { SnackbarHostState() }
    val message = model.message
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        val result = snack.showSnackbar(message.text, message.action.takeIf { message.undo != null }, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
        if (model.message === message) model.message = null
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalTouch provides model.store.settings.vibrate) {
            when (val s = model.screen) {
                is Screen.Use -> UseScreen(model, s)
                is Screen.Edit -> EditScreen(model, s)
                Screen.AddMoney -> AddMoneyScreen(model)
                Screen.Settings -> SettingsScreen(model)
                null -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { when (model.tab) { Tab.CALC -> CalcTab(model); Tab.FORMULAS -> FormulasTab(model); Tab.MONEY -> MoneyTab(model) } }
                    // Beide Leisten sind gleich hoch, damit beim Auswählen nichts verrutscht.
                    if (model.selected.isEmpty()) Actions { Tab.entries.forEach { t -> Action(t.icon, t.label, if (t == model.tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, t == model.tab) { model.show(t) } } }
                    else Selection(model)
                }
            }
        }
        BackHandler(model.screen != null || model.selected.isNotEmpty(), model::back)
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 76.dp))
    }
}

@Composable
private fun Selection(model: CalcModel) = Actions {
    val ids = model.selected
    val red = MaterialTheme.colorScheme.error
    var rate by remember { mutableStateOf<String?>(null) }
    Action(R.drawable.close, "${ids.size} selected", MaterialTheme.colorScheme.primary) { model.selected = emptySet() }
    when (model.tab) {
        Tab.CALC -> {
            val list = model.entries(ids)
            if (list.size == 1) Action(R.drawable.edit, "Edit") { model.reuse(list[0]) }
            Action(R.drawable.copy, "Copy") { model.copy(list.joinToString("\n") { "${model.format.dress(it.text)} = ${model.format.dress(it.result)}" }) }
            Action(R.drawable.trash, "Delete", red) { model.deleteHistory(ids) }
        }
        Tab.FORMULAS -> {
            val on = ids.any { it !in model.store.data.stars }
            Action(R.drawable.star, if (on) "Favorite" else "Unfavorite") { model.star(ids, on) }
            if (model.store.data.own.any { it.id in ids }) Action(R.drawable.trash, "Delete", red) { model.deleteFormulas(ids) }
        }
        Tab.MONEY -> {
            if (ids.size == 1) Action(R.drawable.rate, "Own rate") { if (ids.first() == model.store.settings.home) model.message = Message("Own rates are given in ${ids.first()}. Choose another currency, or change this in the settings.") else rate = ids.first() }
            Action(R.drawable.top, "To top") { model.moneyUp(ids) }
            Action(R.drawable.trash, "Remove", red) { model.removeMoney(ids) }
        }
    }
    rate?.let { OwnRateDialog(model, it) { rate = null } }
}

@Composable
fun MainHeader(model: CalcModel, title: String, sub: String, more: @Composable RowScope.() -> Unit = {}) = Header(title, sub) { more(); IconButton({ model.open(Screen.Settings) }) { Icon(painterResource(R.drawable.settings), "Settings") } }

@Composable
fun Plus(name: String, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.padding(16.dp).size(60.dp).clip(RoundedCornerShape(21.dp)).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onClick).semantics { contentDescription = name }, Alignment.Center,
) { Icon(painterResource(R.drawable.plus), null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }

/** Fläche einer Zeile, gewählt mit etwas Blau. */
@Composable
fun rowColor(on: Boolean) = MaterialTheme.colorScheme.run { if (on) primary.copy(alpha = 0.18f).compositeOver(surfaceContainerLow) else surfaceContainerLow }

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)

/** Kleiner Knopf in einer Karte, grau, aktiv blau. */
@Composable
fun Soft(name: String, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 44.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).padding(14.dp, 8.dp), Alignment.Center,
) { Text(name, color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1) }

@Composable
fun plainField() = Color.Transparent.let { TextFieldDefaults.colors(focusedContainerColor = it, unfocusedContainerColor = it, focusedIndicatorColor = it, unfocusedIndicatorColor = it) }
