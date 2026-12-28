package com.xaytag.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xaytag.app.BuildConfig
import com.xaytag.app.R
import com.xaytag.app.data.Currencies
import com.xaytag.app.data.plural

private enum class Pref { START, POINT, ANGLE, DIGITS, HOME }

private fun ago(time: Long): String {
    val m = ((System.currentTimeMillis() - time) / 60_000).toInt()
    return when { m < 1 -> "just now"; m < 60 -> "${plural(m, "minute")} ago"; m < 1440 -> "${plural(m / 60, "hour")} ago"; else -> "${plural(m / 1440, "day")} ago" }
}

@Composable
private fun Toggle(icon: Int?, title: String, sub: String?, on: Boolean, change: (Boolean) -> Unit) = Line(icon, title, sub, Modifier.toggleable(on, role = Role.Switch, onValueChange = change)) { Switch(on, null, Modifier.padding(start = 12.dp)) }

@Composable
fun SettingsScreen(model: CalcModel) {
    val store = model.store
    val s = store.settings
    var pick by remember { mutableStateOf<Pref?>(null) }
    var stop by remember { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) store.chooseBackup(it) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) model.restore(it) }
    fun open(launch: () -> Unit) { runCatching(launch).onFailure { model.message = Message("Android's file picker is not available") } }
    val points = listOf(false to "1,234.5", true to "1.234,5")
    Column(Modifier.fillMaxSize()) {
        BackHeader("Settings", null, model::back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 80.dp)) {
            item { SectionTitle("Appearance") }
            item {
                Card {
                    Line(R.drawable.calc, "Start view", Tab.entries.firstOrNull { it.id == s.start }?.label, onClick = { pick = Pref.START })
                    Line(null, "Numbers", points.first { it.first == s.comma }.second, onClick = { pick = Pref.POINT })
                    val icon = rememberAppIcon("com.xaytag.app.MainActivity", "com.xaytag.app.Icon")
                    var now by remember { mutableStateOf(icon.current) }
                    IconPicker("App icon", R.drawable.ic_fg, icon, now) { now = it }
                }
            }
            item { SectionTitle("Calculator") }
            item {
                Card {
                    Toggle(R.drawable.formula, "Scientific keys", "sin, √, π and more above the numbers", s.scientific) { on -> store.set { it.copy(scientific = on) } }
                    Line(null, "Angles", if (s.degrees) "Degrees" else "Radians", onClick = { pick = Pref.ANGLE })
                    Line(null, "Precision", "Up to ${s.digits} digits. It always calculates with more.", onClick = { pick = Pref.DIGITS })
                    Toggle(null, "Vibrate on key press", null, s.vibrate) { on -> store.set { it.copy(vibrate = on) } }
                }
            }
            item { SectionTitle("Currency") }
            item {
                Card {
                    Toggle(R.drawable.refresh, "Update rates automatically", "Only when you open the currency view, a few times a day at most", s.autoRates) { on -> store.set { it.copy(autoRates = on) } }
                    Line(null, "Give own rates in", Currencies.of(s.home).let { "${it.code}, ${it.name}" }, onClick = { pick = Pref.HOME })
                    Line(null, "Source", "Free daily rates from the exchange-api project" + if (store.checked > 0) ", loaded ${ago(store.checked)}" else "")
                }
            }
            item { SectionTitle("Quick settings tiles") }
            item { TileList { model.message = Message(it) } }
            item { SectionTitle("Backup") }
            item {
                Card {
                    val status = when {
                        store.backupFolder == null -> "Off. Your own formulas are only on this phone."
                        store.backupError != null -> "Problem: ${store.backupError}"
                        store.backingUp -> "Saving…"
                        else -> "${store.backupFolder!!.lastPathSegment?.substringAfter(':').orEmpty().ifEmpty { "Chosen folder" }}. " + if (store.lastBackup > 0) "Last backup ${ago(store.lastBackup)}" else "Not saved yet"
                    }
                    Line(R.drawable.copy, if (store.backupFolder == null) "Choose backup folder" else "Backup folder", status, onClick = { open { folder.launch(null) } })
                    if (store.backupFolder != null) {
                        Line(null, "Back up now", "Also happens every time you leave the app after a change", onClick = { store.backup(true) })
                        Line(null, "Turn off backup", onClick = { stop = true })
                    }
                    Line(R.drawable.restore, "Restore", "Adds what is missing. Nothing here gets lost.", onClick = { open { file.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } })
                }
            }
            item { SectionTitle("About") }
            item { Card { Line(null, "NFD Calculator ${BuildConfig.VERSION_NAME}", "No Google services. The internet is only used to load exchange rates. What you calculate never leaves the phone.") } }
        }
    }
    val done = { pick = null }
    when (pick) {
        Pref.START -> Choice("Start view", Tab.entries.map { it.id to it.label }, s.start, done) { v -> store.set { it.copy(start = v) } }
        Pref.POINT -> Choice("Numbers", points, s.comma, done) { v -> store.set { it.copy(comma = v) } }
        Pref.ANGLE -> Choice("Angles", listOf(true to "Degrees", false to "Radians"), s.degrees, done) { v -> store.set { it.copy(degrees = v) } }
        Pref.DIGITS -> Choice("Precision", listOf(6, 8, 10, 12, 15).map { it to "$it digits" }, s.digits, done) { v -> store.set { it.copy(digits = v) } }
        Pref.HOME -> Choice("Give own rates in", store.data.currencies.map { it to "$it, ${Currencies.of(it).name}" }, s.home, done) { v -> store.set { it.copy(home = v) } }
        null -> {}
    }
    if (stop) ConfirmDialog("Turn off backup?", "The files already in the folder stay there.", "Turn off", onDismiss = { stop = false }) { store.chooseBackup(null) }
}
