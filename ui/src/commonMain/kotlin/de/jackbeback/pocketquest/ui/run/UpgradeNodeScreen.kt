package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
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
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.run.MemberId
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.UpgradeOption
import de.jackbeback.pocketquest.core.run.applyUpgrade
import de.jackbeback.pocketquest.core.run.markCleared
import de.jackbeback.pocketquest.core.run.offerUpgradeOptions
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER

private data class PickedAction(val memberId: MemberId, val actionId: ActionId)

private sealed interface UpgradeStep {
    data object PickAction : UpgradeStep
    data class PickUpgrade(val picked: PickedAction, val options: List<UpgradeOption>) : UpgradeStep
}

/**
 * docs/59-action-upgrades.md's `NodeType.Upgrade` screen — a 2-step local state machine (pick an
 * action, then pick 1 of 3 rolled upgrades for it), same "swap the sheet content, keep one screen"
 * shape the Guide screen/`ActionDetailsPanel` already use rather than a nav-stack push. No content
 * pool to resolve (unlike `ShopNodeScreen`'s `resolveShopNode`) — every choice is generated live
 * from whichever party member/action the player actually picks.
 */
@Composable
fun UpgradeNodeScreen(run: RunState, cat: Catalog, onRunUpdated: (RunState) -> Unit) {
    var working by remember(run.partyPos) { mutableStateOf(run) }
    var step by remember(run.partyPos) { mutableStateOf<UpgradeStep>(UpgradeStep.PickAction) }

    Column(modifier = Modifier.fillMaxSize().background(PAPER).padding(24.dp)) {
        BasicText("Upgrade an Action", style = TextStyle(color = INK, fontSize = 20.sp))
        Spacer(modifier = Modifier.size(12.dp))

        when (val current = step) {
            UpgradeStep.PickAction -> {
                working.party.forEach { member ->
                    BasicText(member.name, style = TextStyle(color = INK, fontSize = 16.sp), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    // "move" is the engine's own Path-targeted pseudo-action (App.kt's own
                    // TargetMode.Path check) — upgrading movement isn't a meaningful choice here.
                    val actionIds = cat.archetype(member.archetype).actions.filter { cat.actionDef(it).targeting.mode != TargetMode.Path }
                    actionIds.forEach { actionId ->
                        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(cat.actionDef(actionId).name, style = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.weight(1f))
                            InkButton(
                                "Upgrade",
                                onClick = {
                                    val (advancedRng, options) = offerUpgradeOptions(actionId, cat, working.rng)
                                    working = working.copy(rng = advancedRng)
                                    step = UpgradeStep.PickUpgrade(PickedAction(member.memberId, actionId), options)
                                },
                            )
                        }
                    }
                }
            }
            is UpgradeStep.PickUpgrade -> {
                BasicText(
                    "Choose an upgrade for ${cat.actionDef(current.picked.actionId).name}",
                    style = TextStyle(color = INK, fontSize = 14.sp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                if (current.options.isEmpty()) {
                    BasicText("No upgrades available for this action right now.", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
                }
                current.options.forEach { option ->
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        BasicText(option.name, style = TextStyle(color = INK, fontSize = 15.sp))
                        if (option.description.isNotBlank()) {
                            BasicText(option.description, style = TextStyle(color = INK_FAINT, fontSize = 12.sp), modifier = Modifier.padding(top = 2.dp))
                        }
                        InkButton(
                            "Choose",
                            modifier = Modifier.padding(top = 4.dp),
                            onClick = {
                                val updated = applyUpgrade(working, current.picked.memberId, current.picked.actionId, option)
                                onRunUpdated(updated.markCleared())
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.size(8.dp))
                InkButton("Back", onClick = { step = UpgradeStep.PickAction })
            }
        }
    }
}
