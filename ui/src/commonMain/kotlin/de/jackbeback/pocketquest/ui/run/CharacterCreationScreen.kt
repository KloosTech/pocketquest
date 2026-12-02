package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkPanel
import de.jackbeback.pocketquest.ui.ink.InkScreen
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import tech.kloos.kompound.text.KText

private const val ABILITY_POINT_BUY_BUDGET = 2

/**
 * Name, class and the starting ability point-buy, on one page with "Begin" pinned to the bottom.
 * Only archetypes authored as playable are offered (Archetype.kt's `isPlayerCharacter`); the rest of
 * the catalog (monsters) stays reachable through EncounterSpec, just never as a champion.
 */
@Composable
fun CharacterCreationScreen(catalog: Catalog, onCreate: (String, ArchetypeId, AbilityScores) -> Unit) {
    val playable = remember(catalog) { catalog.archetypes.values.filter { it.isPlayerCharacter } }
    var name by remember { mutableStateOf("") }
    var archetype by remember { mutableStateOf(playable.firstOrNull()?.id) }
    var bonuses by remember { mutableStateOf(AbilityScores.ZERO) }
    val chosen = playable.firstOrNull { it.id == archetype }
    val canBegin = name.isNotBlank() && chosen != null

    InkScreen(
        title = "Create a Champion",
        subtitle = "Every hero starts with a name, a calling and two points to spend.",
        bottomBar = {
            InkButton("Begin", modifier = Modifier.fillMaxWidth(), emphasized = canBegin, onClick = { if (canBegin) onCreate(name.trim(), chosen!!.id, bonuses) })
        },
    ) {
        if (playable.isEmpty()) {
            KText("No player-playable archetypes authored yet.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            return@InkScreen
        }

        InkLabel("NAME")
        Spacer(Modifier.height(4.dp))
        InkTextField(name, { name = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Champion name" })
        Spacer(Modifier.height(20.dp))

        InkLabel("CALLING")
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            playable.forEach { def ->
                val selected = def.id == archetype
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .border(if (selected) 3.dp else 1.5.dp, if (selected) INK else INK_FAINT)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { archetype = def.id; bonuses = AbilityScores.ZERO }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArchetypePortrait(catalog, def.id, size = 80.dp)
                    Spacer(Modifier.height(6.dp))
                    KText(def.name, textStyle = TextStyle(color = INK, fontSize = 14.sp, textAlign = TextAlign.Center))
                }
            }
        }
        if (chosen != null && chosen.description.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            KText(chosen.description, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
        }
        Spacer(Modifier.height(20.dp))

        if (chosen != null) {
            val spent = bonuses.str + bonuses.dex + bonuses.con + bonuses.int + bonuses.wis + bonuses.cha
            InkPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkLabel("ABILITIES", modifier = Modifier.weight(1f))
                    KText("${ABILITY_POINT_BUY_BUDGET - spent} of $ABILITY_POINT_BUY_BUDGET points left", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                }
                Spacer(Modifier.height(10.dp))
                val a = chosen.abilities
                val rows = listOf(
                    Triple("STR", a.str to bonuses.str) { v: Int -> bonuses = bonuses.copy(str = v) },
                    Triple("DEX", a.dex to bonuses.dex) { v: Int -> bonuses = bonuses.copy(dex = v) },
                    Triple("CON", a.con to bonuses.con) { v: Int -> bonuses = bonuses.copy(con = v) },
                    Triple("INT", a.int to bonuses.int) { v: Int -> bonuses = bonuses.copy(int = v) },
                    Triple("WIS", a.wis to bonuses.wis) { v: Int -> bonuses = bonuses.copy(wis = v) },
                    Triple("CHA", a.cha to bonuses.cha) { v: Int -> bonuses = bonuses.copy(cha = v) },
                )
                rows.forEach { (label, scores, onChange) -> AbilityPointBuyRow(label, scores.first, scores.second, spent, onChange) }
            }
        }
    }
}

/** One ability's point-buy row: base score from the archetype, +/- stepper spending out of the shared [ABILITY_POINT_BUY_BUDGET] — a stat can take both points, decrementing is always allowed. */
@Composable
private fun AbilityPointBuyRow(label: String, base: Int, ownBonus: Int, totalSpent: Int, onBonusChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        KText(label, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp), modifier = Modifier.width(44.dp))
        KText("${base + ownBonus}", textStyle = TextStyle(color = INK, fontSize = 20.sp), modifier = Modifier.weight(1f).semantics { contentDescription = "ability $label ${base + ownBonus}" })
        InkStepper(
            value = ownBonus,
            min = 0,
            onValueChange = { next -> if (next < ownBonus || totalSpent < ABILITY_POINT_BUY_BUDGET) onBonusChange(next) },
        )
    }
}
