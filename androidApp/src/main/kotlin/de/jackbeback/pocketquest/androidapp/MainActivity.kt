package de.jackbeback.pocketquest.androidapp

import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import de.jackbeback.pocketquest.ui.DebugHooks
import de.jackbeback.pocketquest.ui.run.RunApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // RunApp's Scaffold paints the whole edge-to-edge window (status/nav bar cutouts
        // included) PAPER — a light color, so bar icons need to render dark to stay legible
        // instead of the default light-on-light that was invisible against it.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        // Debug-only shortcuts (instant battle win/loss) — never in a release build.
        DebugHooks.enabled = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val app = application as PocketQuestApplication
        setContent {
            InkKompoundTheme {
                RunApp(
                    catalog = app.catalog,
                    metaRepository = app.metaRepository,
                    runRepository = app.runRepository,
                    pools = app.pools,
                    now = { System.currentTimeMillis() },
                )
            }
        }
    }
}
