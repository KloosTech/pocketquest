package de.jackbeback.pocketquest.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DiceSpec
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.HealStep
import de.jackbeback.pocketquest.core.model.Modifier as ModelModifier
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.RollContext
import de.jackbeback.pocketquest.core.model.RunEffect
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StepCondition
import de.jackbeback.pocketquest.core.model.StepRef
import de.jackbeback.pocketquest.core.model.Targeting
import de.jackbeback.pocketquest.core.rules.targeting.tilesInShape
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import kotlin.math.roundToInt

/**
 * docs/25-action-selection-ui.md: mechanical, auto-generated text for the Details view's right
 * panel — walks [effects] and produces one sentence per top-level template, recursing into
 * [EffectTemplate.RollSave]'s on-success/on-fail branches. Deliberately doesn't mention AP/mana
 * cost — the grid card and Peek header already show that.
 */
fun describeEffects(effects: List<EffectTemplate>, catalog: Catalog): String =
    effects.joinToString(" ") { describeEffect(it, catalog) }

/**
 * docs/43-status-inspect-and-corner-badge.md: same mechanical-text idea as [describeEffects], for a
 * status's own `ON TURN START`/`ON MOVED`/`ON DEATH` lists plus its stack decay — "what does
 * carrying this actually do," not just its name. Reuses [describeEffects] wholesale rather than
 * duplicating the per-EffectTemplate phrasing. docs/58-guide-system.md: leads with [StatusDef.description]
 * (hand-authored flavor) when present, ahead of the mechanical text.
 */
fun describeStatus(def: StatusDef, catalog: Catalog): String = buildString {
    if (def.description.isNotBlank()) append(def.description).append(" ")
    if (def.onTurnStart.isNotEmpty()) append(describeEffects(def.onTurnStart, catalog)).append(" ")
    if (def.onMoved.isNotEmpty()) append("Each tile moved: ${describeEffects(def.onMoved, catalog)} ")
    if (def.onDeath.isNotEmpty()) append("On death: ${describeEffects(def.onDeath, catalog)} ")
    if (def.onHitByAttack.isNotEmpty()) append("When hit by an attack: ${describeEffects(def.onHitByAttack, catalog)} ")
    if (def.decayStacksPerTurn > 0) {
        val plural = if (def.decayStacksPerTurn != 1) "s" else ""
        append("Loses ${def.decayStacksPerTurn} stack$plural at the end of your turn.")
    }
}.trim()

private fun describeEffect(effect: EffectTemplate, catalog: Catalog): String = when (effect) {
    is EffectTemplate.RollAttack ->
        if (effect.hits > 1) {
            "Does [${effect.ability.name}] Attack roll ${effect.hits} times, each hit doing ${diceText(effect.damage)} ${effect.damageType.name} damage."
        } else {
            "Does [${effect.ability.name}] Attack roll which does ${diceText(effect.damage)} ${effect.damageType.name} damage."
        }
    is EffectTemplate.RollSave -> buildString {
        // NEEDED_IMPROVEMENTS.md: effect.dc is only a fallback for a sourceless save (no caster —
        // e.g. a status's own tick); every real action-cast save ignores it and derives 10 + the
        // caster's own ability modifier instead (Handlers.kt's rollSave, SAVE_DC_BASE). No live
        // caster is available here to compute an actual number, so this describes the formula.
        append("Causes [${effect.ability.name}] Save vs DC 10 + caster's ${effect.ability.name} modifier.")
        if (effect.onSuccess.isNotEmpty()) append(" On success: ${describeEffects(effect.onSuccess, catalog)}")
        if (effect.onFail.isNotEmpty()) append(" On fail: ${describeEffects(effect.onFail, catalog)}")
    }
    // docs/58-guide-system.md: StackRef.StatusOn (e.g. Shield Bash's Guard-charge bonus) used to
    // describe as a flat "Deals 0 ... damage" with the perStack scaling silently unexplained —
    // TickingStatus stays the existing "per stack" phrasing (still meaningless outside a status's
    // own tick, same as before), StatusOn names which status/entity the scaling actually reads.
    is EffectTemplate.DealDamage -> when (val stacksOf = effect.stacksOf) {
        is StackRef.StatusOn -> "Deals ${effect.amount} ${effect.damageType.name} damage (+${effect.perStack} per stack of ${catalog.statusDef(stacksOf.status).name})."
        StackRef.TickingStatus -> when {
            effect.perStack != 0 && effect.amount == 0 -> "Deals ${effect.perStack} ${effect.damageType.name} damage per stack."
            effect.perStack != 0 -> "Deals ${effect.amount} ${effect.damageType.name} damage (+${effect.perStack} per stack)."
            else -> "Deals ${effect.amount} ${effect.damageType.name} damage."
        }
    }
    is EffectTemplate.Push -> "Pushes the target ${effect.distance} tiles away."
    is EffectTemplate.Heal -> "Heals ${effect.amount} HP."
    // docs/58-guide-system.md: "the target" was fine for EachTarget/Caster/Slot, actively
    // misleading for Ref.AdjacentEnemies (Bleed's on-death spread) — it never hits "the target."
    is EffectTemplate.ApplyStatus -> {
        val who = if (effect.target == Ref.AdjacentEnemies) "nearby enemies" else "the target"
        "Applies ${catalog.statusDef(effect.status).name} (${effect.stacks}x) to $who."
    }
    is EffectTemplate.Teleport -> "Teleports the target."
    is EffectTemplate.SpawnEntity -> "Summons ${catalog.archetype(effect.archetype).name}."
    is EffectTemplate.DestroyEntity -> "Destroys the target."
    is EffectTemplate.ShowMessage -> "Shows a message."
    is EffectTemplate.RemoveStatus -> "Removes ${catalog.statusDef(effect.status).name}."
    is EffectTemplate.OpenGate -> "Opens a gate."
    is EffectTemplate.SetTerrain -> "Changes the terrain of one tile."
    is EffectTemplate.SetHazard -> {
        val hazard = effect.hazard
        if (hazard != null) "Sets ${catalog.hazardDef(hazard).name} on one tile." else "Clears whatever hazard is on one tile."
    }
}

/**
 * docs/58-guide-system.md: one sentence per [ModelModifier] — shared by Archetype.innateModifiers,
 * StatusDef.modifiers, ItemDef.modifiers in the Guide's Bestiary/Statuses/Items entries.
 */
fun describeModifiers(modifiers: List<ModelModifier>): String =
    modifiers.joinToString(" ") { m ->
        when (m) {
            is ModelModifier.Add -> "+${m.value} ${m.stat.name}."
            is ModelModifier.Mul -> "×${m.factor} ${m.stat.name}."
            is ModelModifier.Override -> "${m.stat.name} set to ${m.value}."
            is ModelModifier.Grant -> "Grants ${m.flag.name}."
            is ModelModifier.Resist -> "${m.level.name} to ${m.damageType.name} damage."
            is ModelModifier.Roll -> "${m.side.name} on ${describeRollContext(m.ctx)} rolls."
        }
    }

private fun describeRollContext(ctx: RollContext): String = when (ctx) {
    is RollContext.AttackRoll -> "attack"
    is RollContext.SavingThrow -> "${ctx.ability.name} save"
    is RollContext.AbilityCheck -> "${ctx.skill.name} check"
}

private fun describeStepRef(ref: StepRef): String = when (ref) {
    StepRef.StatusSource -> "whoever applied this"
    StepRef.Attacker -> "the attacker"
    is StepRef.Fixed -> "a fixed entity"
}

private fun describeStepCondition(condition: StepCondition): String = buildString {
    condition.refWithinTiles?.let { append(" if they're within $it tile(s)") }
    if (condition.requiresTags.isNotEmpty()) append(" against ${condition.requiresTags.joinToString("/") { it.name }} damage")
    if (condition.excludesTags.isNotEmpty()) append(" (not ${condition.excludesTags.joinToString("/") { it.name }})")
}

/**
 * docs/58-guide-system.md: the first time these pipeline steps get put into words anywhere — the
 * Designer's own DamageStepEditor shows only structured fields, no prose preview. Mirrors
 * [describeEffect]'s one-sentence-per-step shape; reads the same way `DamageSteps.kt`'s own
 * resolver logic applies them (docs/18-damage-pipeline.md's fixed step order).
 */
fun describeDamageSteps(steps: List<DamageStep>): String =
    steps.joinToString(" ") { step ->
        when (step) {
            is DamageStep.Retarget -> "Redirects damage to ${describeStepRef(step.to)}${describeStepCondition(step.condition)}."
            is DamageStep.Split -> "Splits ${(step.fraction * 100).roundToInt()}% of damage to ${describeStepRef(step.to)}${describeStepCondition(step.condition)}."
            is DamageStep.Prevent -> "Prevents damage${describeStepCondition(step.condition)}."
            is DamageStep.Convert -> "Converts ${step.from?.name ?: "all"} damage to ${step.to.name}."
            is DamageStep.Scale -> "×${step.factor} ${step.onlyType?.name ?: "all"} damage."
            is DamageStep.Reduce -> "Reduces ${step.onlyType?.name ?: "all"} damage by ${step.flat}."
            is DamageStep.Absorb -> "Absorbed by temporary HP first."
            is DamageStep.Reflect -> "Reflects ${(step.fraction * 100).roundToInt()}% of damage back${step.type?.let { " as ${it.name}" } ?: ""}."
        }
    }

/** docs/58-guide-system.md: doc18's HealInstance counterpart — a much shorter list than [describeDamageSteps]'s. */
fun describeHealSteps(steps: List<HealStep>): String =
    steps.joinToString(" ") { step ->
        when (step) {
            is HealStep.Prevent -> "Prevents healing${describeStepCondition(step.condition)}."
            is HealStep.Scale -> "×${step.factor} healing."
        }
    }

/** docs/58-guide-system.md: ItemDef.useEffects — the RunEffect list a consumable applies on Use. */
fun describeRunEffects(effects: List<RunEffect>): String =
    effects.joinToString(" ") { e ->
        when (e) {
            is RunEffect.GrantCurrency -> "Grants ${e.amount} gold."
            is RunEffect.GrantItem -> "Grants an item."
            is RunEffect.LoseItem -> "Removes an item."
            is RunEffect.DamageParty -> "Deals ${e.amount} damage to ${e.target.name}."
            is RunEffect.HealParty -> "Heals ${e.amount} HP to ${e.target.name}."
            is RunEffect.ForceCombat -> "Starts a fight."
        }
    }

private fun diceText(spec: DiceSpec): String {
    val mod = when {
        spec.modifier > 0 -> "+${spec.modifier}"
        spec.modifier < 0 -> "${spec.modifier}"
        else -> ""
    }
    return "${spec.count}d${spec.sides}$mod"
}

/**
 * docs/25's abstract shape preview — no real map/LoS, same "no map/party needed" approach
 * `:designer`'s `PreviewPanel` already uses for `preview()`. [origin] is the caster's cell,
 * [affected] the tiles [Shape] would hit, both in a small synthetic grid built just large enough
 * to fit — never the real battle map's dimensions.
 */
data class ShapePreview(val origin: GridPos, val affected: Set<GridPos>)

fun previewShape(targeting: Targeting): ShapePreview {
    val range = when (val r = targeting.range) {
        Range.Melee -> 1
        Range.SelfRange -> 0
        is Range.Tiles -> r.n
    }
    val extent = when (val s = targeting.shape) {
        Shape.Single -> 1
        is Shape.Sphere -> s.radius
        is Shape.Cone -> s.length
        is Shape.Line -> s.length
        is Shape.Rect -> maxOf(s.width, s.height)
        is Shape.Pattern -> (s.cardinal + s.diagonal).maxOfOrNull { maxOf(kotlin.math.abs(it.col), kotlin.math.abs(it.row)) } ?: 1
    }
    val half = maxOf(range + extent, 3)
    val size = half * 2 + 1
    val map = BattleMap(size, size)
    val origin = GridPos(0, half)
    val point = GridPos(minOf(range, size - 1), half)
    val affected = tilesInShape(origin, point, targeting.shape, map)
    return ShapePreview(origin, affected)
}

private const val SHAPE_PREVIEW_CELL_DP = 20

/**
 * docs/25-action-selection-ui.md: the abstract shape/AoE grid — [ShapePreview.origin] highlighted
 * as the caster, [ShapePreview.affected] as what the shape would hit. No real map/LoS, purely
 * illustrative. Public: shared by the in-game Details view (`App.kt`'s `ActionDetailsPanel`) and
 * `:designer`'s `ActionPanel.kt`, which shows the same live preview while authoring.
 */
@Composable
fun ShapePreviewGrid(preview: ShapePreview, modifier: Modifier = Modifier) {
    val cells = preview.affected + preview.origin
    val minCol = cells.minOf { it.col }
    val maxCol = cells.maxOf { it.col }
    val minRow = cells.minOf { it.row }
    val maxRow = cells.maxOf { it.row }
    Column(modifier = modifier) {
        for (row in minRow..maxRow) {
            Row {
                for (col in minCol..maxCol) {
                    val pos = GridPos(col, row)
                    val color = when {
                        pos == preview.origin -> Color(0xFF2E7D32)
                        pos in preview.affected -> Color(0xFFB71C1C)
                        else -> PAPER
                    }
                    Box(modifier = Modifier.size(SHAPE_PREVIEW_CELL_DP.dp).border(1.dp, INK_FAINT).background(color))
                }
            }
        }
    }
}

private const val ACTION_ICON_SIZE_DP = 36

/**
 * docs/25: the icon slot on an action card/Details banner — a real sprite when authored, otherwise
 * a generic placeholder glyph (never a missing/blank slot). Generic enough (just a bitmap-or-glyph
 * box) that docs/58-guide-system.md's Status/Bestiary/Item Guide entries reuse it verbatim too, not
 * just actions.
 */
@Composable
fun ActionIcon(bitmap: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(ACTION_ICON_SIZE_DP.dp).border(1.dp, INK_FAINT).background(PAPER),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            KText("✦", textStyle = TextStyle(color = INK_FAINT, fontSize = 18.sp))
        }
    }
}

/**
 * docs/25's Details view — swapped into the bottom sheet by `App.kt`'s `ActionCard` swipe gesture,
 * entirely orthogonal to `Selection`: browsing here never starts targeting or touches the board,
 * mirrors `InspectPanel`'s existing full-sheet-swap-plus-[onBack] convention. docs/58-guide-system.md:
 * promoted from `private` in `App.kt` to public here — already fully self-contained (`actionId`,
 * `icon`, `catalog`, `onBack`, no live `GameState`/caster needed), so it's reused verbatim by the
 * Guide screen's Actions category, not just the in-combat swipe-left flow.
 */
@Composable
fun ActionDetailsPanel(actionId: ActionId, icon: ImageBitmap?, catalog: Catalog, onBack: () -> Unit) {
    val def = catalog.actionDef(actionId)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(icon, modifier = Modifier.padding(end = 8.dp))
            KText(def.name, textStyle = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        Row {
            ShapePreviewGrid(remember(def.targeting) { previewShape(def.targeting) }, modifier = Modifier.padding(end = 12.dp))
            KText(
                describeEffects(def.effects, catalog),
                textStyle = TextStyle(color = INK, fontSize = 13.sp),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.size(12.dp))
        InkButton("Back", onClick = onBack)
    }
}
