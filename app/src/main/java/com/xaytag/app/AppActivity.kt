package com.xaytag.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.xaytag.app.ui.CalcModel
import com.xaytag.app.ui.Root
import com.xaytag.app.ui.Screen
import com.xaytag.app.ui.Tab

/** Im Manifest starten die Icons über activity-alias. Der erste heißt .MainActivity und darf nie umbenannt werden. */
class AppActivity : ComponentActivity() {
    private val model: CalcModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sonst legt Android einen weißen Streifen hinter die drei Knöpfe.
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) follow(intent)
        setContent { AppTheme { Root(model) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }

    /** Von einer Kachel. Eine angefangene Formel bleibt offen. */
    private fun follow(i: Intent) {
        if (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 || model.screen is Screen.Edit) return
        val tab = when (i.action) { CALCULATOR -> Tab.CALC; CURRENCY -> Tab.MONEY; else -> return }
        model.jump(tab)
    }

    override fun onStart() {
        super.onStart()
        model.freshRates()
    }

    companion object { const val CALCULATOR = "com.xaytag.app.CALCULATOR"; const val CURRENCY = "com.xaytag.app.CURRENCY" }
}
