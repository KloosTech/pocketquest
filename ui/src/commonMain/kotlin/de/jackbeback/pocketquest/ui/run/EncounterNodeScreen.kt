package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EncounterPool
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.run.EventCheckOutcome
import de.jackbeback.pocketquest.core.run.MemberId
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.finishEncounter
import de.jackbeback.pocketquest.core.run.markCleared
import de.jackbeback.pocketquest.core.run.previewEventCheck
import de.jackbeback.pocketquest.core.run.resolveEncounterNode
import de.jackbeback.pocketquest.core.run.resolveEncounterSkipCheck
import de.jackbeback.pocketquest.core.run.startEncounter
import de.jackbeback.pocketquest.ui.App
import de.jackbeback.pocketquest.ui.DebugHooks
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkPanel
import de.jackbeback.pocketquest.ui.ink.InkScreen
import de.jackbeback.pocketquest.ui.ink.PAPER

/**
 * docs/61-flexible-encounters-and-trigger-zones.md's "arrive on an Encounter tile" step — wraps the
 * old inline Combat/Elite/Boss dispatch in `RunApp.kt`'s `RunScreen`, now also handling
 * [TriggerContent.Encounter.skipCheck] when the resolved trigger zone carries one: the party picks
 * who attempts it (same "preview every candidate's odds first" flow `EventChoice`'s own check
 * already has), success marks the tile cleared without ever calling `startEncounter` (no gold/loot
 * — you avoided the fight, not won it), failure proceeds exactly like a tile with no skip check.
 */
@Composable
fun EncounterNodeScreen(
    run: RunState,
    catalog: Catalog,
    content: TriggerContent.Encounter,
    pools: List<EncounterPool>,
    onOpenSettings: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenGuide: () -> Unit,
    settings: GameplaySettings,
    onRunUpdated: (RunState) -> Unit,
) {
    val skipCheck = content.skipCheck
    var skipDeclined by remember(run.partyPos) { mutableStateOf(false) }
    var lastOutcome by remember(run.partyPos) { mutableStateOf<EventCheckOutcome?>(null) }

    if (skipCheck != null && !skipDeclined) {
        val outcome = lastOutcome
        InkScreen(
            title = "A way around?",
            subtitle = "Succeed a check to avoid this fight entirely: no reward, but no risk either.",
            bottomBar = {
                when {
                    outcome != null && !outcome.success -> InkButton("Continue to battle", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = { skipDeclined = true })
                    outcome == null -> InkButton("Just fight", modifier = Modifier.fillMaxWidth(), onClick = { skipDeclined = true })
                }
            },
        ) {
            if (outcome != null) {
                InkPanel(selected = true) {
                    KText(
                        if (outcome.success) "Success! The party slips past unseen." else "Failed. The fight is on.",
                        textStyle = TextStyle(color = INK, fontSize = 18.sp),
                    )
                    Spacer(Modifier.size(4.dp))
                    KText("Rolled ${outcome.d20} + ${outcome.breakdown.total} vs DC ${outcome.dc}", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                }
            } else {
                InkLabel("WHO ATTEMPTS IT?")
                Spacer(Modifier.size(8.dp))
                run.party.forEach { member ->
                    val preview = previewEventCheck(run, skipCheck, member.memberId, catalog)
                    val sign = if (preview.total >= 0) "+" else ""
                    InkPanel(
                        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            val (updated, result) = resolveEncounterSkipCheck(run, skipCheck, member.memberId, catalog)
                            lastOutcome = result
                            onRunUpdated(if (result.success) updated.markCleared() else updated)
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ArchetypePortrait(catalog, member.archetype, size = 48.dp)
                            Spacer(Modifier.width(12.dp))
                            KText(member.name, textStyle = TextStyle(color = INK, fontSize = 16.sp), modifier = Modifier.weight(1f))
                            KText("$sign${preview.total}", textStyle = TextStyle(color = INK, fontSize = 20.sp))
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                }
            }
        }
        return
    }

    val handle = run.encounter
    if (handle == null) {
        LaunchedEffect(run.partyPos) {
            val (spec, advancedRng) = resolveEncounterNode(run, content, pools, catalog)
            onRunUpdated(startEncounter(run.copy(rng = advancedRng), spec, catalog))
        }
        CenteredMessage("Entering battle…")
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            App(
                initialState = handle.resolver.state,
                catalog = catalog,
                onEncounterEnd = { final -> onRunUpdated(finishEncounter(run, final, catalog)) },
                onOpenSettings = onOpenSettings,
                onOpenInventory = onOpenInventory,
                onOpenGuide = onOpenGuide,
                settings = settings,
            )
            if (DebugHooks.enabled) {
                // finishEncounter only reads the party's entity HP (+ loot/rng) from the final state, so
                // "win" is just the untouched encounter state and "lose" zeroes every party entity.
                Column(modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    InkButton("Debug: Win", onClick = { onRunUpdated(finishEncounter(run, handle.resolver.state, catalog)) })
                    Spacer(Modifier.size(8.dp))
                    InkButton("Debug: Lose", onClick = {
                        val state = handle.resolver.state
                        val fallen = state.copy(entities = state.entities.map { e ->
                            if (e.id in handle.memberToEntity.values) e.copy(health = e.health?.copy(current = 0)) else e
                        })
                        onRunUpdated(finishEncounter(run, fallen, catalog))
                    })
                }
                // Same as Win, but every loot container counts as opened — the only way to reach the loot-reveal screen without playing the map out.
                InkButton("Debug: Win + loot", modifier = Modifier.padding(top = 8.dp), onClick = {
                    val state = handle.resolver.state
                    onRunUpdated(finishEncounter(run, state.copy(openedLoot = state.openedLoot + state.lootPlacements.map { it.at }), catalog))
                })
                }
            }
        }
    }
}
