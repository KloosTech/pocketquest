package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.run.RunOutcome
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.text.KText

/**
 * Final screen of a run. States what the outcome does to the meta layer, mirroring
 * `resolveRunOutcome` (docs/11, docs/12): on Success the run's gold and unequipped items bank and
 * the champions return; on Failure they are forfeited and the party is lost for good (permadeath).
 * Display only — the caller still performs the resolution on [onContinue].
 */
@Composable
internal fun RunEndScreen(run: RunState, outcome: RunOutcome, onContinue: () -> Unit) {
    val won = outcome == RunOutcome.Success
    val names = run.party.joinToString(", ") { it.name }
    Column(modifier = Modifier.fillMaxSize().background(PAPER).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            KText(if (won) "Victory!" else "The party has fallen…", textStyle = TextStyle(color = INK, fontSize = 32.sp))
            Spacer(Modifier.height(8.dp))
            KText(
                if (won) "$names returns from the road." else "$names did not return.",
                textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp),
            )
            Spacer(Modifier.height(32.dp))
            SummaryLine("Reached", "Act ${run.act}")
            SummaryLine(if (won) "Gold banked" else "Gold lost", "${run.gold}")
            SummaryLine(if (won) "Items banked" else "Items lost", "${run.inventory.items.size}")
            if (!won) {
                Spacer(Modifier.height(16.dp))
                KText("Fallen champions are gone for good.", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
        }
        InkButton("Continue", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = onContinue)
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        KText(label, textStyle = TextStyle(color = INK, fontSize = 16.sp))
        KText(value, textStyle = TextStyle(color = INK, fontSize = 16.sp))
    }
}
