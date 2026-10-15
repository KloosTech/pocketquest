package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpStrings
import de.jackbeback.pocketquest.designer.help.entry

/*
 * Compose-free so it can be tested without a UI: which help belongs to a node and a port, and what a node's tooltip says.
 * The header colour is derived from the same [FxGroup] the legend lists, so the two cannot disagree (Improvements.md E-04).
 */

/** What an effect does, as far as the header colour is concerned. [Start] is the list's own marker, not an effect. */
enum class FxGroup(val help: HelpKey) {
    Start(HelpKey.GroupStart),
    Damage(HelpKey.GroupDamage),
    Heal(HelpKey.GroupHeal),
    Status(HelpKey.GroupStatus),
    Movement(HelpKey.GroupMovement),
    Branch(HelpKey.GroupBranch),
    World(HelpKey.GroupWorld),
    Summon(HelpKey.GroupSummon),
    Message(HelpKey.GroupMessage),
}

fun EffectTemplate.group(): FxGroup = when (this) {
    is EffectTemplate.DealDamage, is EffectTemplate.RollAttack, is EffectTemplate.DestroyEntity -> FxGroup.Damage
    is EffectTemplate.Heal, is EffectTemplate.RemoveStatus -> FxGroup.Heal
    is EffectTemplate.ApplyStatus -> FxGroup.Status
    is EffectTemplate.Push, is EffectTemplate.Teleport -> FxGroup.Movement
    is EffectTemplate.RollSave -> FxGroup.Branch
    is EffectTemplate.SetTerrain, is EffectTemplate.SetHazard, is EffectTemplate.OpenGate -> FxGroup.World
    is EffectTemplate.SpawnEntity -> FxGroup.Summon
    is EffectTemplate.ShowMessage -> FxGroup.Message
}

fun EffectTemplate.helpKey(): HelpKey = when (this) {
    is EffectTemplate.DealDamage -> HelpKey.FxDealDamage
    is EffectTemplate.ApplyStatus -> HelpKey.FxApplyStatus
    is EffectTemplate.RemoveStatus -> HelpKey.FxRemoveStatus
    is EffectTemplate.RollAttack -> HelpKey.FxRollAttack
    is EffectTemplate.RollSave -> HelpKey.FxRollSave
    is EffectTemplate.Push -> HelpKey.FxPush
    is EffectTemplate.Teleport -> HelpKey.FxTeleport
    is EffectTemplate.SpawnEntity -> HelpKey.FxSpawnEntity
    is EffectTemplate.DestroyEntity -> HelpKey.FxDestroyEntity
    is EffectTemplate.Heal -> HelpKey.FxHeal
    is EffectTemplate.ShowMessage -> HelpKey.FxShowMessage
    is EffectTemplate.OpenGate -> HelpKey.FxOpenGate
    is EffectTemplate.SetTerrain -> HelpKey.FxSetTerrain
    is EffectTemplate.SetHazard -> HelpKey.FxSetHazard
}

/** Help for an output port id (`out`, `next`, `success`, `fail`, `wallHit`); `null` for ids the graph does not define. */
fun portHelpKey(port: String): HelpKey? = when (port) {
    PORT_OUT -> HelpKey.PortCast
    PORT_NEXT -> HelpKey.PortThen
    PORT_SUCCESS -> HelpKey.PortSuccess
    PORT_FAIL -> HelpKey.PortFail
    PORT_WALL_HIT -> HelpKey.PortWallHit
    else -> null
}

/**
 * The hover text of an effect node: what the effect is, its [summary] in full (the node body clips it at three lines, and
 * an "Invalid reference: …" must be readable whole), then what each of its output ports does.
 */
fun nodeTooltipText(strings: HelpStrings, template: EffectTemplate, summary: String): String = buildString {
    val kind = strings.entry(template.helpKey())
    append(kind.title).append(" — ").append(strings.entry(template.group().help).title)
    append("\n").append(kind.text)
    append("\n\n").append(summary)
    val ports = outputPorts(template).mapNotNull { portHelpKey(it) }.map { strings.entry(it) }
    if (ports.isNotEmpty()) {
        append("\n")
        ports.forEach { append("\n").append(it.title).append(": ").append(it.text) }
    }
}
