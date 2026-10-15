@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.designer.graph.EffectListEditor
import de.jackbeback.pocketquest.designer.help.RefContext
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.core.model.GatePlacement
import de.jackbeback.pocketquest.core.model.TriggerId
import de.jackbeback.pocketquest.core.model.TriggerPlacement
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel


// docs/CLEANUP.md #2: split out of MapEditorPanel.kt — the click-an-existing-thing-to-edit-it
// overlay panels specific to the combat map editor (triggers, gates). PropInstanceEditorPanel/
// DecorationEditorPanel moved to PropWidgets.kt instead — they share TINT_SWATCHES with each
// other and are reused outside this editor, unlike these two.

/**
 * docs/36-map-triggers.md: reuses [EffectTemplateListEditor] verbatim — the exact composable
 * `ActionDef.effects`/`StatusDef.onTurnStart` already use, since a trigger's effect list is typed
 * exactly `List<EffectTemplate>`, nothing trigger-specific about it. Anchored over the canvas rather
 * than a separate side panel — the trigger cell it's editing is still visible (highlighted DANGER
 * on the canvas) right behind it.
 */
@Composable
internal fun TriggerEditorPanel(
    trigger: TriggerPlacement,
    catalog: Catalog,
    gateIds: List<GateId>,
    onChange: (TriggerPlacement) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OverlayEditorPanel(
        title = "TRIGGER at (${trigger.at.col}, ${trigger.at.row})",
        onDelete = onDelete,
        onClose = onClose,
        modifier = modifier,
    ) {
        EffectListEditor(
            trigger.effects,
            catalog,
            owner = "trigger:${trigger.id.raw}",
            onChange = { effects -> onChange(trigger.copy(effects = effects)) },
            modifier = Modifier.padding(top = 8.dp),
            gateIds = gateIds,
            refContext = RefContext.MapTrigger,
        )
    }
}

/**
 * docs/48-gates-and-wander-ai.md: sprite pickers (leaving [GatePlacement.closedSprite] unset is the
 * secret-door amendment — renders as plain wall instead of visible bars) plus a [requiredTriggers]
 * multi-select (the multi-trigger unlock amendment) — no other author-typed fields, a gate's
 * geometry is painted on the canvas, not edited here.
 */
@Composable
internal fun GateEditorPanel(
    gate: GatePlacement,
    triggerIds: List<TriggerId>,
    onChange: (GatePlacement) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OverlayEditorPanel(
        title = "GATE (${gate.edges.size} edge${if (gate.edges.size == 1) "" else "s"})",
        onDelete = onDelete,
        onClose = onClose,
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("CLOSED", modifier = Modifier.padding(end = 4.dp))
            SpritePicker(gate.closedSprite, onSelect = { onChange(gate.copy(closedSprite = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("OPEN", modifier = Modifier.padding(end = 4.dp))
            SpritePicker(gate.openSprite, onSelect = { onChange(gate.copy(openSprite = it)) })
        }
        InkLabel("REQUIRED TRIGGERS (opens once ALL fire, alongside any authored OpenGate effect)", modifier = Modifier.padding(top = 8.dp))
        if (triggerIds.isEmpty()) {
            InkLabel("no triggers on this map yet")
        } else {
            Row {
                triggerIds.forEachIndexed { i, id ->
                    val selected = id in gate.requiredTriggers
                    InkButton(
                        "Trigger ${i + 1}",
                        modifier = Modifier.padding(end = 4.dp),
                        emphasized = selected,
                        onClick = {
                            val updated = if (selected) gate.requiredTriggers - id else gate.requiredTriggers + id
                            onChange(gate.copy(requiredTriggers = updated))
                        },
                    )
                }
            }
        }
    }
}
