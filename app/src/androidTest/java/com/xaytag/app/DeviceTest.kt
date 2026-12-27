package com.xaytag.app

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.xaytag.app.core.*
import com.xaytag.app.data.Currencies
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/** Bedient die App wie ein Nutzer. Bilder landen auf dem Zweig "shots", bei Fehlern als FAIL-*.png. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context: Context = inst.targetContext
    private val store = (context.applicationContext as App).store
    private val device = UiDevice.getInstance(inst)
    private val shots = File(context.filesDir, "shots").apply { mkdirs() }

    @get:Rule val onFailure = object : TestWatcher() {
        override fun failed(e: Throwable?, d: Description) { device.takeScreenshot(File(shots, "FAIL-${d.methodName}.png")) }
    }

    private fun <T> main(work: () -> T): T { var out: Result<T>? = null; inst.runOnMainSync { out = runCatching(work) }; return out!!.getOrThrow() }
    private fun rates(day: LocalDate = LocalDate.now()) = "{\"date\":\"$day\",\"usd\":{\"usd\":1" + Currencies.all.keys.joinToString("") { c -> ",\"${c.lowercase()}\":" + (mapOf("USD" to "1", "EUR" to "0.9", "PYG" to "7200", "BRL" to "5.4", "ARS" to "1450")[c] ?: "2") } + "}}"

    @Before fun setUp() {
        device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); device.executeShellCommand("cmd uimode night no"); device.setOrientationNatural()
        // Automatisch laden ist aus, damit die Kurse in den Bildern immer dieselben sind
        main { store.change { Data(Settings(home = "PYG", autoRates = false), currencies = listOf("PYG", "USD", "EUR", "BRL", "ARS")) }; store.keepRates(rates()) }
    }
    @After fun tidy() { device.executeShellCommand("cmd uimode night no"); device.setOrientationNatural(); device.unfreezeRotation() }

    private fun launch() {
        context.startActivity(Intent(context, AppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        obj("Settings"); device.waitForIdle()
    }
    private fun shot(name: String) { device.waitForIdle(1500); Thread.sleep(700); device.takeScreenshot(File(shots, "$name.png")) }
    private fun find(t: String): UiObject2? = inst.uiAutomation.clearCache().let { device.findObject(By.desc(t).pkg(context.packageName)) ?: device.findObject(By.text(t).pkg(context.packageName)) }
    private fun obj(t: String): UiObject2 { repeat(40) { find(t)?.let { return it }; Thread.sleep(200) }; device.takeScreenshot(File(shots, "FAIL-at-${t.filter { it.isLetterOrDigit() }}.png")); throw AssertionError("'$t' nicht gefunden") }
    private fun tap(vararg t: String) = t.forEach { x -> var ok = false; repeat(4) { if (!ok) try { obj(x).click(); device.waitForIdle(1500); ok = true } catch (_: StaleObjectException) {} } }
    private fun gone(t: String) { repeat(40) { if (find(t) == null) return; Thread.sleep(200) }; throw AssertionError("'$t' noch da") }
    private fun reach(t: String) { repeat(12) { if (find(t) != null) return; device.findObject(By.scrollable(true).pkg(context.packageName)).scroll(Direction.DOWN, 0.6f); device.waitForIdle() }; obj(t) }
    private fun fields() = device.findObjects(By.clazz("android.widget.EditText").pkg(context.packageName))

    @Test fun calculate() {
        launch(); shot("01-empty")
        tap("1", "2", "0", "0", "Times", "3", "Point", "5"); obj("Display 1,200×3.5"); obj("= 4,200")
        tap("Equals"); obj("Display 4,200"); assertEquals("1200×3.5", store.data.history.last().text)
        tap("Plus", "1", "0", "Percent", "Equals"); obj("Display 4,620")
        tap("1", "Divide", "3", "Equals", "Times", "3", "Equals"); obj("Display 1")
        tap("Clear", "Square root", "9", "Plus", "sin", "3", "0", "Brackets", "Equals"); obj("Display 3.5")
        tap("5", "Divide", "0", "Equals"); obj("Can't divide by zero"); shot("02-error")
        tap("Erase", "2", "Equals"); obj("Display 2.5")
        tap("More functions"); obj("sin⁻¹"); shot("03-second"); tap("More functions")
        // Altes Ergebnis wieder benutzen
        tap("Clear", "2", "Times", "= 2.5"); obj("Display 2×2.5"); shot("04-calculator")
        val d = obj("Display 2×2.5").visibleBounds
        device.click(d.right - 100, d.centerY()); device.waitForIdle(); tap("7"); gone("Display 2×2.5"); assertNull(find("Display 2×2.57")); shot("05-cursor")
        obj("= 2.5").longClick(); obj("1 selected"); shot("06-select"); tap("Delete"); gone("= 2.5"); tap("Undo"); obj("= 2.5")
    }

    @Test fun look() {
        main { store.change { it.copy(stars = setOf("ohm", "drop1"), history = listOf(Entry(1, "1250×1.1", "1375"), Entry(2, "√(3)×380×12×0.85", "6713.36766704"), Entry(3, "85000÷7200", "11.8055555556"))) } }
        for (mode in listOf("light", "dark")) {
            device.executeShellCommand("cmd uimode night ${if (mode == "dark") "yes" else "no"}"); Thread.sleep(800)
            launch(); tap("2", "4", "0", "Times", "1", "Point", "5"); shot("10-calc-$mode")
            tap("Formulas"); obj("Search formulas"); shot("11-formulas-$mode")
            tap("Voltage drop, single-phase or DC"); obj("Next"); shot("12-formula-$mode"); device.pressBack()
            tap("Currency"); obj("PYG"); shot("13-money-$mode"); tap("Settings"); shot("14-settings-$mode"); device.pressBack()
        }
        device.executeShellCommand("cmd uimode night no"); main { store.set { it.copy(comma = true) } }
        launch(); tap("Currency"); obj("720.000 PYG"); tap("Calculator"); device.setOrientationLeft(); Thread.sleep(1500); shot("15-landscape"); tap("Currency"); shot("16-landscape-money")
    }

    @Test fun formula() {
        launch(); tap("Formulas", "Ohm's law"); obj("I = U ÷ R")
        tap("R is ", "5", "0"); obj("Result 4.4")
        tap("Unit of I: A", "mA"); obj("Result 4,400"); shot("20-ohm")
        // Umstellen: der Strom bleibt als Wert stehen
        tap("Find R"); obj("Result 50"); obj("I is 4,400")
        tap("Calculator"); obj("Display 50")
        tap("Formulas"); obj("Search formulas").click(); fields()[0].text = "copper"; obj("Resistance of a wire"); shot("21-search")
        fields()[0].text = "voltage drop, single"; tap("Voltage drop, single-phase or DC", "L is ", "3", "0", "I is ", "1", "6"); obj("Next standard size: 4 mm²"); shot("22-cable")
        launch(); tap("Formulas", "Ohm's law"); obj("Result 50")
    }

    @Test fun ownFormula() {
        launch(); tap("Formulas", "New formula"); obj("Formula")
        fields()[0].text = "Labor"; fields()[1].text = "K = h × s +"; obj("Not finished yet"); fields()[1].text = "K = h × s + m"; obj("Reads as K = h × s + m"); shot("30-new")
        tap("Save"); obj("K = h × s + m"); assertEquals("Labor", store.data.own.single().name)
        tap("h is ", "3", "s is ", "8", "0", "0", "0", "0", "m is ", "5", "0", "0", "0"); obj("Result 245,000"); shot("31-own")
        tap("Delete"); gone("Labor"); assertTrue(store.data.own.isEmpty()); tap("Undo"); obj("Labor"); assertEquals(1, store.data.own.size)
        obj("Labor").longClick(); tap("Favorite"); obj("Favorites")
    }

    @Test fun money() {
        launch(); tap("Currency"); obj("720,000 PYG"); obj("90.00 EUR")
        tap("2", "5"); obj("180,000 PYG"); tap("PYG", "7", "2", "0", "0", "0"); obj("10.00 USD"); obj("9.00 EUR")
        obj("USD").longClick(); tap("Own rate"); obj("What does 1 USD cost?"); fields()[0].text = "7,000"; obj("1 USD = 7,000 PYG"); shot("40-own-rate"); tap("Save")
        obj("Own rate: 7,000 PYG"); obj("10.29 USD"); obj("9.00 EUR"); shot("41-own-rate-list")
        tap("Undo"); obj("10.00 USD")
        reach("Add currency"); tap("Add currency"); fields()[0].text = "chile"; tap("Chilean Peso"); assertTrue("CLP" in store.data.currencies)
        obj("EUR").longClick(); tap("Remove"); gone("EUR")
        assertTrue("${Currencies.all.size}", Currencies.all.size in 140..200 && "DEM" !in Currencies.all && Currencies.of("PYG").places == 0)
    }

    /** Lädt wirklich aus dem Internet. */
    @Test fun loadsRates() {
        main { store.keepRates(null) }
        val e = runBlocking { var r: String? = "?"; kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { r = store.update(true) }; r }
        assertNull(e); val r = store.rates!!
        assertTrue("${r.day}", r.day > LocalDate.now().minusDays(5)); assertTrue("${r.perDollar["PYG"]}", r.perDollar["PYG"]!! > BigDecimal(3000)); assertTrue("${r.perDollar.size}", r.perDollar.size > 140)
        android.util.Log.e("NFD", "Kurse ${r.day}: PYG ${r.perDollar["PYG"]}, EUR ${r.perDollar["EUR"]}, fehlt ${Currencies.all.keys - r.perDollar.keys}")
        launch(); tap("Currency"); obj("USD"); shot("42-real-rates")
        // Ohne Internet bleiben die alten
        device.executeShellCommand("cmd connectivity airplane-mode enable"); Thread.sleep(2000)
        try { tap("Update rates"); obj("Could not load new rates, using the saved ones"); assertEquals(r.day, store.rates!!.day) } finally { device.executeShellCommand("cmd connectivity airplane-mode disable") }
    }

    @Test fun keepsEverything() {
        launch(); tap("7", "Times", "6", "Equals"); obj("Display 42")
        runBlocking { store.flush() }
        val again = main { com.xaytag.app.data.Store(context.applicationContext) }
        assertEquals(store.data, again.data); assertEquals(store.rates, again.rates)
    }
}
