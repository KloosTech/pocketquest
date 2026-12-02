package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.OrnamentRule
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.text.KText

/** Shown on `Screen.Splash` while `RunApp` loads `MetaState`/`RunState` — the title card the app opens on. No app icon/native SplashScreen API yet (docs/45's Android pass deferred that); this is the in-app gate only. */
@Composable
fun SplashScreen() {
    Box(modifier = Modifier.fillMaxSize().background(PAPER), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp)) {
            KText("POCKETQUEST", textStyle = TextStyle(color = INK, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp))
            Spacer(Modifier.height(12.dp))
            OrnamentRule()
            Spacer(Modifier.height(12.dp))
            KText("Dice, steel and a long road.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            Spacer(Modifier.height(48.dp))
            KText("Loading…", textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp))
        }
    }
}
