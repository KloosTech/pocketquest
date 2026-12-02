package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.EventChoice
import de.jackbeback.pocketquest.core.model.EventPool
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import de.jackbeback.pocketquest.core.run.EventChoiceResolution
import de.jackbeback.pocketquest.core.run.MemberId
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.previewEventCheck
import de.jackbeback.pocketquest.core.run.resolveEventChoice
import de.jackbeback.pocketquest.core.run.resolveEventNode
import de.jackbeback.pocketquest.ui.DiceRollOverlay
import de.jackbeback.pocketquest.ui.ModifierChip
import de.jackbeback.pocketquest.ui.RollCard
import de.jackbeback.pocketquest.ui.VisualWorld
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkPanel
import de.jackbeback.pocketquest.ui.ink.InkScreen

/**
 * docs/13-encounters-and-events.md's Events section. The picked [de.jackbeback.pocketquest.core.model.EventDef]
 * is resolved once per node visit (`remember(run.partyPos)`), not re-rolled on every recomposition —
 * if the app restarts before a choice is made, the pick simply happens again from `run.rng` (which
 * was never advanced in the saved [RunState]), same accepted "no persisted mid-node state" tradeoff
 * doc13 already makes for a shop's offered stock.
 *
 * docs/22-dice-roll-ui-and-ability-checks.md: a checked [EventChoice] no longer auto-picks a roller
 * or auto-resolves the instant it's picked — the player chooses who attempts it (seeing every
 * candidate's own modifier first), then sees the DC/breakdown card and explicitly rolls, matching
 * combat's now-real roll card rather than the old silent one-line outcome.
 */
@Composable
fun EventNodeScreen(run: RunState, cat: Catalog, content: TriggerContent.Event, pools: List<EventPool>, onResolved: (RunState) -> Unit) {
    val (event, rngAfterPick) = remember(run.partyPos) { resolveEventNode(run, content, pools, cat) }
    val runAfterPick = remember(run.partyPos) { run.copy(rng = rngAfterPick) }
    var pendingChoice by remember(run.partyPos) { mutableStateOf<EventChoice?>(null) }
    var pendingRoller by remember(run.partyPos) { mutableStateOf<MemberId?>(null) }
    var resolution by remember(run.partyPos) { mutableStateOf<EventChoiceResolution?>(null) }
    var rollTrigger by remember(run.partyPos) { mutableStateOf(0L) }
    // DiceRoll/RollCard only ever read world.scaled() (i.e. .speed) — no real entities/board exist
    // here at all, this event screen isn't a battle, so the cheapest legal GameState is enough.
    val world = remember {
        VisualWorld(
            initial = GameState(entities = emptyList(), map = BattleMap(1, 1), turn = TurnState(1, emptyList(), 0, TurnPhase.Main), rng = RngState(0L)),
            tilePx = 48f,
        )
    }

    val result = resolution
    val choice = pendingChoice
    val roller = pendingRoller
    val check = choice?.check
    val checkLabel = check?.let { it.skill?.name ?: "${it.ability.name} Check" }

    InkScreen(
        title = event.title,
        bottomBar = {
            when {
                result != null -> InkButton("Continue", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = { onResolved(result.run) })
                choice != null && check != null && roller == null -> InkButton("Cancel", modifier = Modifier.fillMaxWidth(), onClick = { pendingChoice = null })
                choice != null && check != null -> {
                    InkButton("Roll", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = {
                        resolution = resolveEventChoice(runAfterPick, choice, roller!!, cat)
                        rollTrigger++
                    })
                    InkButton("Back", modifier = Modifier.fillMaxWidth(), onClick = { pendingRoller = null })
                }
                else -> event.choices.forEach { c ->
                    InkButton(
                        c.label,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (c.check == null) {
                                resolution = resolveEventChoice(runAfterPick, c, runAfterPick.party.first().memberId, cat)
                            } else {
                                pendingChoice = c
                            }
                        },
                    )
                }
            }
        },
    ) {
        // The story beat stays on screen through every step, so the player never loses what they are deciding about.
        InkPanel {
            KText(event.body, textStyle = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(Modifier.size(16.dp))

        when {
            result != null -> {
                result.checkOutcome?.let { outcome ->
                    val overlay = DiceRollOverlay(
                        id = rollTrigger,
                        title = checkLabel ?: "Check",
                        result = outcome.d20,
                        target = outcome.dc,
                        breakdown = outcome.breakdown,
                        succeeded = outcome.success,
                        otherResult = outcome.otherD20,
                    )
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { RollCard(overlay = overlay, world = world) }
                    Spacer(Modifier.size(16.dp))
                }
                InkPanel(selected = true) { KText(result.text, textStyle = TextStyle(color = INK, fontSize = 15.sp)) }
            }
            choice != null && check != null && checkLabel != null -> {
                // Player-reported gap: the DC screen showed a target number and modifier chips
                // but never said WHAT was being rolled until after the fact — named up front here.
                InkLabel(checkLabel.uppercase())
                Spacer(Modifier.size(8.dp))
                if (roller == null) {
                    KText("Who attempts this?", textStyle = TextStyle(color = INK, fontSize = 15.sp))
                    Spacer(Modifier.size(8.dp))
                    runAfterPick.party.forEach { member ->
                        val preview = previewEventCheck(runAfterPick, check, member.memberId, cat)
                        val sign = if (preview.total >= 0) "+" else ""
                        InkPanel(modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pendingRoller = member.memberId }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArchetypePortrait(cat, member.archetype, size = 48.dp)
                                Spacer(Modifier.width(12.dp))
                                KText(member.name, textStyle = TextStyle(color = INK, fontSize = 16.sp), modifier = Modifier.weight(1f))
                                KText("$sign${preview.total}", textStyle = TextStyle(color = INK, fontSize = 20.sp))
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                    }
                } else {
                    val preview = previewEventCheck(runAfterPick, check, roller, cat)
                    InkPanel {
                        KText("DIFFICULTY CLASS", textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp))
                        KText("${check.dc}", textStyle = TextStyle(color = INK, fontSize = 36.sp))
                        Spacer(Modifier.size(8.dp))
                        Row { preview.terms.forEach { ModifierChip(it) } }
                    }
                }
            }
        }
    }
}
