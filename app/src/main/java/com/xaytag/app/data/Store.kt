package com.xaytag.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.xaytag.app.core.*
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private val BACKUP = Regex("NFD Calculator \\d{4}-\\d\\d-\\d\\d\\.json")
private const val KEEP = 14
private const val HOUR = 3_600_000L

/** Alles in einer kleinen Datei, die Kurse in einer zweiten. Nur vom Hauptthread benutzen. */
class Store(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val file = AtomicFile(File(context.filesDir, "calculator.json"))
    private val rateFile = AtomicFile(File(context.filesDir, "rates.json"))
    /** Gehört zu diesem Handy und nicht in die Sicherung. */
    private val state = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    var data by mutableStateOf(load()); private set
    val settings get() = data.settings
    var rates by mutableStateOf(runCatching { readRates(String(rateFile.readFully(), Charsets.UTF_8)) { it in Currencies.all } }.getOrNull()); private set
    var checked by mutableStateOf(state.getLong("rates", 0)); private set
    var loading by mutableStateOf(false); private set
    var backupFolder by mutableStateOf(state.getString("backup", null)?.let(Uri::parse)); private set
    var lastBackup by mutableStateOf(state.getLong("lastBackup", 0)); private set
    var backupError by mutableStateOf<String?>(null); private set
    var backingUp by mutableStateOf(false); private set

    private fun load(): Data {
        val text = try { String(file.readFully(), Charsets.UTF_8) } catch (_: IOException) { return first() }
        return try { readData(Json.read(text)) } catch (e: Exception) {
            // Lieber neu anfangen als abstürzen, aber die kaputte Datei aufheben.
            Log.e("NFD", "Datei unlesbar", e)
            runCatching { File(context.filesDir, "calculator.broken.json").writeText(text) }
            first()
        }
    }

    /** Beim ersten Start: Währung aus Mobilfunknetz, SIM oder Region. Dafür braucht es keine Berechtigung. */
    private fun first(): Data {
        val phone = context.getSystemService(TelephonyManager::class.java)
        val country = listOf(runCatching { phone?.networkCountryIso }.getOrNull(), runCatching { phone?.simCountryIso }.getOrNull(), Locale.getDefault().country).firstOrNull { !it.isNullOrBlank() }.orEmpty().uppercase(Locale.ROOT)
        val home = Currencies.of(Locale("", country)) ?: "USD"
        val near = if (country == "PY") listOf("BRL", "ARS") else emptyList()
        return Data(Settings(comma = DecimalFormatSymbols.getInstance().decimalSeparator == ',', home = home), currencies = (listOf(home, "USD", "EUR") + near).distinct())
    }

    fun change(work: (Data) -> Data) {
        val new = work(data)
        if (new == data) return
        data = new
        state.edit { putLong("changed", System.currentTimeMillis()) }
        scope.launch(disk) { save(file, Json.write(new.map())) }
    }
    fun set(work: (Settings) -> Settings) = change { it.copy(settings = work(it.settings)) }

    private fun save(to: AtomicFile, text: String) {
        val out = to.startWrite()
        try { out.write(text.toByteArray()); to.finishWrite(out) } catch (e: IOException) { to.failWrite(out); Log.e("NFD", "Speichern", e) }
    }
    /** Wartet, bis alles auf dem Speicher ist. */
    suspend fun flush() = withContext(disk) {}

    // Kurse

    /** Gibt es ein Problem, kommt es als Text zurück. Die alten Kurse bleiben dann. */
    suspend fun update(force: Boolean): String? {
        val now = System.currentTimeMillis()
        if (loading || !force && (!settings.autoRates || rates != null && now - checked in 0..8 * HOUR)) return null
        loading = true
        return try {
            val text = withContext(Dispatchers.IO) {
                SOURCES.firstNotNullOfOrNull { u -> runCatching { download(u).also { readRates(it) { c -> c in Currencies.all } } }.onFailure { Log.w("NFD", "Kurse von $u: ${it.message}") }.getOrNull() }
            } ?: return if (rates == null) "No rates yet. Check the internet connection." else "Could not load new rates, using the saved ones"
            keepRates(text)
            null
        } finally { loading = false }
    }

    fun keepRates(text: String?) {
        rates = text?.let { t -> readRates(t) { it in Currencies.all } }
        checked = if (text == null) 0 else System.currentTimeMillis()
        state.edit { putLong("rates", checked) }
        scope.launch(disk) { if (text != null) save(rateFile, text) else rateFile.delete() }
    }

    private fun download(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            // Nichts über Handy oder App verraten
            c.setRequestProperty("User-Agent", "NFD"); c.setRequestProperty("Accept-Language", "en")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { String(it.readNBytes(2_000_000), Charsets.UTF_8) }
        } finally { c.disconnect() }
    }

    // Sicherung

    fun chooseBackup(uri: Uri?) {
        val resolver = context.contentResolver
        backupFolder?.takeIf { it != uri }?.let { runCatching { resolver.releasePersistableUriPermission(it, READ_WRITE) } }
        if (uri != null) runCatching { resolver.takePersistableUriPermission(uri, READ_WRITE) }
        backupFolder = uri; backupError = null; lastBackup = 0
        state.edit { putString("backup", uri?.toString()); remove("lastBackup") }
        if (uri != null) backup(true)
    }

    fun backup(force: Boolean = false) {
        val folder = backupFolder ?: return
        if (backingUp || !force && backupError == null && lastBackup >= state.getLong("changed", 0)) return
        backingUp = true
        val time = System.currentTimeMillis()
        val text = Json.write(data.map())
        scope.launch {
            backupError = withContext(disk) {
                try {
                    val tree = SafTree(context, folder)
                    tree.write(listOf("NFD Calculator ${LocalDate.now()}.json"), text.toByteArray())
                    tree.list(emptyList()).filter { !it.dir && BACKUP.matches(it.name) }.map { it.name }.sortedDescending().drop(KEEP).forEach { tree.delete(listOf(it)) }
                    null
                } catch (e: Exception) { e.message ?: "The backup folder can't be written" }
            }
            backingUp = false
            if (backupError == null) { lastBackup = time; state.edit { putLong("lastBackup", time) } }
        }
    }

    /** Fügt hinzu, was fehlt. Eigene Einstellungen bleiben. */
    suspend fun restore(uri: Uri): String {
        val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { String(it.readNBytes(5_000_000), Charsets.UTF_8) } } ?: throw IOException("This file can't be read")
        val map = runCatching { Json.read(text) as Map<*, *> }.getOrNull()?.takeIf { it["app"] == "NFD Calculator" } ?: throw IOException("This is not a backup of NFD Calculator")
        val old = data
        change { it.merge(readData(map)) }
        return if (data == old) "Everything was already here" else "Restored ${plural(data.own.size - old.own.size, "formula")}, ${plural(data.history.size - old.history.size, "calculation")}"
    }

    companion object {
        /** Freie Daten (CC0), täglich neu. Die zweite Adresse hilft, wenn die erste nicht geht. */
        val SOURCES = listOf("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json", "https://latest.currency-api.pages.dev/v1/currencies/usd.min.json")
    }
}

fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
