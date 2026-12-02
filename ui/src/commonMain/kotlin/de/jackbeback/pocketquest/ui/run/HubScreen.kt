package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.meta.ChampionId
import de.jackbeback.pocketquest.core.meta.ChampionStatus
import de.jackbeback.pocketquest.core.meta.MetaState
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.progression.maxPartySize
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkPanel
import de.jackbeback.pocketquest.ui.ink.InkScreen
import tech.kloos.kompound.text.KText

/**
 * The roster between runs: tap champions to pick the party (up to what Party mode allows), with
 * "Start Run" pinned to the bottom. Same "☰" menu as the in-run battle menu (docs/47) for
 * Inventory, Guide and Settings.
 */
@Composable
fun HubScreen(
    meta: MetaState,
    catalog: Catalog,
    onOpenSettings: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenGuide: () -> Unit,
    onCreateChampion: () -> Unit,
    onStartRun: (List<ChampionId>) -> Unit,
) {
    var selected by remember { mutableStateOf(setOf<ChampionId>()) }
    val available = meta.roster.values.filter { it.status == ChampionStatus.Available }
    val max = maxPartySize(meta)
    InkScreen(
        title = "Your Champions",
        subtitle = if (max == 1) "Pick a champion to send on the road." else "Pick up to $max champions for the party.",
        trailing = {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                InkButton("☰", onClick = { menuOpen = true })
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { KText("Equipment", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenInventory() })
                    DropdownMenuItem(text = { KText("Guide", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenGuide() })
                    DropdownMenuItem(text = { KText("Settings", textStyle = TextStyle(color = INK, fontSize = 14.sp)) }, onClick = { menuOpen = false; onOpenSettings() })
                }
            }
        },
        bottomBar = {
            InkButton("Create New Champion", modifier = Modifier.fillMaxWidth(), onClick = onCreateChampion)
            InkButton(
                if (selected.isEmpty()) "Start Run" else "Start Run (${selected.size})",
                modifier = Modifier.fillMaxWidth(),
                emphasized = selected.isNotEmpty(),
                onClick = { if (selected.isNotEmpty()) onStartRun(selected.toList()) },
            )
        },
    ) {
        if (available.isEmpty()) {
            KText("No champions are home right now.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
        }
        available.forEach { record ->
            val isSelected = record.id in selected
            InkPanel(
                selected = isSelected,
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    selected = when {
                        isSelected -> selected - record.id
                        selected.size < max -> selected + record.id
                        else -> selected
                    }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArchetypePortrait(catalog, record.archetype, size = 64.dp)
                    Spacer(Modifier.width(14.dp))
                    androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                        KText(record.name, textStyle = TextStyle(color = INK, fontSize = 18.sp))
                        KText(catalog.archetypes[record.archetype]?.name ?: "", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                    }
                    if (isSelected) KText("In party", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
