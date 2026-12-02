package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.applyRest
import de.jackbeback.pocketquest.core.run.toEntity
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.text.KText

/**
 * A Rest tile's screen. Shows what the camp will do per party member (HP before → after, from the
 * same [applyRest] the Continue button commits — no second implementation of the heal rule), with
 * Continue pinned to the bottom edge where a thumb reaches. The heal itself is applied by the caller
 * on [onContinue]; nothing here mutates state.
 */
@Composable
fun RestNodeScreen(run: RunState, cat: Catalog, onContinue: () -> Unit) {
    val healed = applyRest(run, cat).party.associateBy { it.memberId }
    Column(modifier = Modifier.fillMaxSize().background(PAPER).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            KText("Rest", textStyle = TextStyle(color = INK, fontSize = 32.sp))
            Spacer(Modifier.height(8.dp))
            KText("The party makes camp and recovers.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            Spacer(Modifier.height(32.dp))
            run.party.forEach { member ->
                RestMemberRow(member, healed.getValue(member.memberId), cat)
                Spacer(Modifier.height(16.dp))
            }
        }
        InkButton("Continue", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = onContinue)
    }
}

@Composable
private fun RestMemberRow(before: PartyMember, after: PartyMember, cat: Catalog) {
    val maxHp = before.toEntity(cat).stats(cat).maxHp
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            KText(before.name, textStyle = TextStyle(color = INK, fontSize = 16.sp))
            KText(if (before.hp == after.hp) "${before.hp} / $maxHp HP" else "${before.hp} → ${after.hp} / $maxHp HP", textStyle = TextStyle(color = INK, fontSize = 14.sp))
        }
        Spacer(Modifier.height(6.dp))
        // Bar: faint = current HP, solid = HP after rest, both over the empty track.
        Box(modifier = Modifier.fillMaxWidth().height(10.dp).background(INK_FAINT.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(after.hp.toFloat() / maxHp).background(INK.copy(alpha = 0.55f)))
            Box(Modifier.fillMaxHeight().fillMaxWidth(before.hp.toFloat() / maxHp).background(INK))
        }
    }
}
