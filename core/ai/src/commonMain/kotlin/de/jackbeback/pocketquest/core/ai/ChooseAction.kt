package de.jackbeback.pocketquest.core.ai

import de.jackbeback.pocketquest.core.model.ActionCtx
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.AiActionCategory
import de.jackbeback.pocketquest.core.model.AiCondition
import de.jackbeback.pocketquest.core.model.AiGoal
import de.jackbeback.pocketquest.core.model.AiTargetPreference
import de.jackbeback.pocketquest.core.model.AiTargetRelation
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameEvent
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.chebyshevDistanceTo
import de.jackbeback.pocketquest.core.rules.action.allActions
import de.jackbeback.pocketquest.core.rules.action.canPerform
import de.jackbeback.pocketquest.core.rules.action.preview
import de.jackbeback.pocketquest.core.rules.action.tauntedBy
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.rules.targeting.affectedBy
import de.jackbeback.pocketquest.core.rules.targeting.findPath
import de.jackbeback.pocketquest.core.rules.targeting.hasLineOfSight
import de.jackbeback.pocketquest.core.rules.targeting.legalTargets
import de.jackbeback.pocketquest.core.rules.targeting.pathCost
import de.jackbeback.pocketquest.core.rules.targeting.rangeInTiles
import de.jackbeback.pocketquest.core.rules.targeting.reachableTiles

/** What the AI decided to do, and why — `score` is exposed for tests/debugging, not used by the caller. Only meaningful for a [defaultScoredChoice] pick; a tier-driven pick carries 0. */
data class AiDecision(val actionId: ActionId, val ctx: ActionCtx, val score: Int)

/**
 * docs/21-ai-behavior-spec.md: walks the archetype's [de.jackbeback.pocketquest.core.model.AiProfileDef]
 * tiers top-down; the first tier whose condition holds AND whose goal resolves to a legal decision
 * wins. A condition holding but resolving to nothing legal falls through to the NEXT tier, not to
 * "do nothing" — [resolveGoal] returning null just continues the loop. Falling off the end
 * (including the zero-config empty-tiers default) uses [defaultScoredChoice], doc05's original
 * "enumerate legal actions, run each in Expected mode, score the resulting event list" — kept
 * verbatim as the fallback, not replaced.
 */
fun chooseAction(state: GameState, entityId: EntityId, cat: Catalog): AiDecision? {
    val entity = state.byId[entityId] ?: return null
    // Fog of war: an entity standing on a tile the party has never revealed does nothing this turn —
    // same "no legal decision" outcome the caller already treats as "pass the turn," not a new code
    // path. `revealedTiles` is only ever non-empty on a map with fogOfWar on (updateRevealedTiles'
    // own no-op rule), so this never fires on a map with fog off without needing a separate check.
    if (entity.pos != null && entity.pos !in state.revealedTiles && state.map.fogOfWar) return null
    val archetype = cat.archetype(entity.archetype)
    val profile = cat.aiProfileOrDefault(archetype.aiProfile)
    for (tier in profile.tiers) {
        if (!holds(tier.condition, state, entityId, cat)) continue
        resolveGoal(tier.goal, state, entityId, cat)?.let { return it }
    }
    return defaultScoredChoice(state, entityId, cat)
}

/**
 * doc05's original `chooseAction`, unchanged behavior — enumerates every action the entity's
 * archetype knows plus anything a level feature granted it, every legal target for each, filters
 * through `canPerform`, scores each candidate with [preview] in `Expected` mode, returns the best.
 * Returns null if nothing is legal — the caller passes the turn.
 *
 * Deliberately still out of scope: `TargetMode.Point`/`Path` (ground-targeted AoE, movement) are not
 * enumerated — picking a movement destination is a pathfinding/positioning problem, not a same-shape
 * extension of this one; [AiGoal.Retreat]/[AiGoal.Approach] are the tiered system's own answer to
 * that. `TargetMode.Direction` — a real content need once (`Basic Arrow`) — IS now enumerated, in
 * [candidateContexts] itself (aims at each other entity's own position, keeps whatever the real
 * `affectedBy()` actually connects to).
 */
private fun defaultScoredChoice(state: GameState, entityId: EntityId, cat: Catalog): AiDecision? {
    val entity = state.byId[entityId] ?: return null
    val faction = entity.actor?.faction

    var best: AiDecision? = null
    for (actionId in entity.allActions(cat)) {
        val def = cat.actionDef(actionId)
        for (ctx in candidateContexts(state, entityId, def, cat)) {
            if (canPerform(state, entityId, def, ctx, cat).isNotEmpty()) continue
            val result = preview(state, entityId, actionId, ctx, cat)
            val score = score(result.events, faction, state)
            // A negative score means this candidate nets out hurting the AI's own side (e.g. a
            // TargetFilter left at "Any" let it swing on an ally) — never the best available option,
            // even when nothing else is legal. Passing the turn beats actively harming an ally.
            if (score >= 0 && (best == null || score > best.score)) {
                best = AiDecision(actionId, ctx, score)
            }
        }
    }
    return best
}

private fun candidateContexts(state: GameState, caster: EntityId, def: ActionDef, cat: Catalog): List<ActionCtx> {
    val casterEntity = state.byId[caster] ?: return emptyList()
    val casterPos = casterEntity.pos ?: return emptyList()
    return when (def.targeting.mode) {
        TargetMode.SelfOnly -> listOf(ActionCtx(caster, targets = listOf(caster), point = casterPos))
        TargetMode.SingleEntity -> narrowedByTaunt(state, casterEntity, legalTargets(state, caster, def, cat), cat).map { point ->
            ActionCtx(caster, targets = affectedBy(state, def, caster, point), point = point)
        }
        // `legalTargets` for Direction mode is every VISIBLE tile in range (matching what a human's
        // aim-picker offers), not just occupied ones — far too broad to enumerate one candidate per
        // tile here. Instead aim at each OTHER entity's own position (same set SingleEntity narrows
        // via taunt from) and let the real affectedBy() decide what a shot aimed there actually hits
        // — correct for both Shape.Single ("hits exactly that tile") and Shape.Line (8-way compass
        // snap from origin toward the aim point, per Shapes.kt) without this file reimplementing
        // either. A candidate that hits nothing (blocked LoS, out of the traced line entirely) is
        // dropped rather than offered as an empty-target ActionCtx.
        TargetMode.Direction -> narrowedByTaunt(state, casterEntity, state.entities.filter { it.id != caster }.mapNotNull { it.pos }.toSet(), cat)
            .mapNotNull { point ->
                val targets = affectedBy(state, def, caster, point)
                if (targets.isEmpty()) null else ActionCtx(caster, targets = targets, point = point)
            }
        TargetMode.Point, TargetMode.Path -> emptyList()
    }
}

/**
 * doc10/doc18: Taunt "lives in :core:ai's target selection" — restricts candidates to whichever
 * taunter(s) are among them, when any are. Scoped naturally to enemy-facing actions only: an
 * ally-heal's [legal] set is never going to contain the (enemy-of-the-caster) taunter's position to
 * begin with, so this only ever narrows something that was already enemy-targeting. If the
 * taunter(s) aren't legal targets for THIS action at all — out of range, blocked LoS, wrong weapon
 * — [legal] is returned unchanged rather than narrowing to nothing: taunt binds the choice among
 * reachable options, it doesn't invent a target the action mechanically can't reach.
 */
private fun narrowedByTaunt(state: GameState, caster: Entity, legal: Set<GridPos>, cat: Catalog): Set<GridPos> {
    val tauntedBy = caster.tauntedBy(cat)
    if (tauntedBy.isEmpty()) return legal
    val onlyTaunters = legal.filterTo(mutableSetOf()) { pos -> state.occupancy[pos] in tauntedBy }
    return onlyTaunters.ifEmpty { legal }
}

/**
 * A damage-maximizing heuristic, nothing more: enemy damage/deaths are good,
 * self/ally damage/deaths are bad, everything else (status application,
 * resource spend) is unscored — there is no way to tell a buff from a debuff
 * from the event alone without inspecting `StatusDef.modifiers`, and that is
 * more sophistication than a first pass needs.
 */
private fun score(events: List<GameEvent>, aiFaction: Faction?, state: GameState): Int {
    var total = 0
    for (event in events) {
        when (event) {
            is GameEvent.DamageTaken -> {
                val hostile = state.byId[event.target]?.actor?.faction != aiFaction
                total += if (hostile) event.amount else -event.amount
            }
            is GameEvent.Died -> {
                val hostile = state.byId[event.target]?.actor?.faction != aiFaction
                total += if (hostile) 1000 else -1000
            }
            else -> Unit
        }
    }
    return total
}

// --- docs/21-ai-behavior-spec.md: tiered condition/goal evaluation ---

private fun hpPercent(entity: Entity, cat: Catalog): Int? {
    val hp = entity.health?.current ?: return null
    val max = entity.stats(cat).maxHp
    return if (max <= 0) 0 else (hp * 100) / max
}

/** Shared by [resolveMoveRelativeToNearestEnemy] and [AiCondition.HasLineOfSightToNearestEnemy] — same "nearest by Chebyshev distance" notion of "the" nearest enemy everywhere in this file. */
private fun nearestEnemyPos(state: GameState, pos: GridPos, faction: Faction?): GridPos? =
    state.entities
        .filter { it.actor?.faction != faction }
        .mapNotNull { it.pos }
        .minByOrNull { it.chebyshevDistanceTo(pos) }

/**
 * Whether [entityId] has any legal target for [actionId]/[category] right now — the same
 * `candidateContexts`/`canPerform` enumeration [resolveUseAction]/[defaultScoredChoice] use, not a
 * reimplementation. Backs [AiCondition.CanUseAction]; factored out so that condition and
 * [resolveUseAction] can never disagree about what "legal" means.
 */
private fun hasLegalUseActionTarget(state: GameState, entityId: EntityId, cat: Catalog, actionId: ActionId?, category: AiActionCategory?): Boolean {
    val entity = state.byId[entityId] ?: return false
    val faction = entity.actor?.faction
    for (candidateId in entity.allActions(cat)) {
        if (actionId != null && candidateId != actionId) continue
        val def = cat.actionDef(candidateId)
        if (category != null && categoryOf(def, faction, cat) != category) continue
        for (ctx in candidateContexts(state, entityId, def, cat)) {
            if (canPerform(state, entityId, def, ctx, cat).isEmpty()) return true
        }
    }
    return false
}

/** "Ally"/"enemy" match `defaultScoredChoice`'s own `score()` notion of hostility: any different faction counts as an enemy, same faction (excluding self) counts as an ally. */
private fun holds(condition: AiCondition, state: GameState, entityId: EntityId, cat: Catalog): Boolean {
    val self = state.byId[entityId] ?: return false
    val faction = self.actor?.faction
    return when (condition) {
        AiCondition.Always -> true
        is AiCondition.SelfHpBelow -> (hpPercent(self, cat) ?: 100) < condition.percent
        is AiCondition.AnyAllyHpBelow -> state.entities.any {
            it.id != entityId && it.actor?.faction == faction && (hpPercent(it, cat) ?: 100) < condition.percent
        }
        is AiCondition.AnyEnemyHpBelow -> state.entities.any {
            it.actor?.faction != faction && (hpPercent(it, cat) ?: 100) < condition.percent
        }
        AiCondition.IsTaunted -> self.tauntedBy(cat).isNotEmpty()
        is AiCondition.HasStatus -> self.statuses.any { it.def == condition.status }
        is AiCondition.EnemyCountInRange -> {
            val pos = self.pos ?: return false
            val count = state.entities.count { other ->
                other.actor?.faction != faction && other.pos?.let { it.chebyshevDistanceTo(pos) <= condition.range } == true
            }
            count >= condition.atLeast
        }
        is AiCondition.Not -> !holds(condition.condition, state, entityId, cat)
        is AiCondition.SelfManaBelow -> {
            val max = self.stats(cat).maxMana
            val current = self.resources?.mana ?: 0
            val percent = if (max <= 0) 0 else (current * 100) / max
            percent < condition.percent
        }
        is AiCondition.SelfManaAtLeast -> (self.resources?.mana ?: 0) >= condition.amount
        AiCondition.ReactionAvailable -> self.resources?.reactionUsed == false
        AiCondition.HasLineOfSightToNearestEnemy -> {
            val pos = self.pos ?: return false
            val enemy = nearestEnemyPos(state, pos, faction) ?: return false
            hasLineOfSight(pos, enemy, state.map)
        }
        AiCondition.IsAdjacentToAlly -> {
            val pos = self.pos ?: return false
            state.entities.any { it.id != entityId && it.actor?.faction == faction && it.pos?.let { p -> p.chebyshevDistanceTo(pos) <= 1 } == true }
        }
        is AiCondition.AllyCountInRange -> {
            val pos = self.pos ?: return false
            val count = state.entities.count { other ->
                other.id != entityId && other.actor?.faction == faction && other.pos?.let { it.chebyshevDistanceTo(pos) <= condition.range } == true
            }
            count >= condition.atLeast
        }
        AiCondition.SelfConcentrating -> self.concentrating != null
        is AiCondition.AnyAllyHasStatus -> state.entities.any {
            it.id != entityId && it.actor?.faction == faction && it.statuses.any { s -> s.def == condition.status }
        }
        is AiCondition.AnyEnemyHasStatus -> state.entities.any {
            it.actor?.faction != faction && it.statuses.any { s -> s.def == condition.status }
        }
        AiCondition.AnyEnemyConcentrating -> state.entities.any { it.actor?.faction != faction && it.concentrating != null }
        is AiCondition.RoundAtLeast -> state.turn.round >= condition.round
        is AiCondition.CanUseAction -> hasLegalUseActionTarget(state, entityId, cat, condition.actionId, condition.category)
    }
}

private fun resolveGoal(goal: AiGoal, state: GameState, entityId: EntityId, cat: Catalog): AiDecision? = when (goal) {
    is AiGoal.UseAction -> resolveUseAction(goal, state, entityId, cat)
    AiGoal.Retreat -> resolveMoveRelativeToNearestEnemy(state, entityId, cat, toward = false)
    AiGoal.Approach -> resolveMoveRelativeToNearestEnemy(state, entityId, cat, toward = true)
    AiGoal.Wander -> resolveWander(state, entityId, cat)
}

/**
 * A filter+preference layered on the same [candidateContexts] enumeration [defaultScoredChoice]
 * uses — narrows to [AiGoal.UseAction.category] (when set), then picks the candidate
 * [AiGoal.UseAction.targetPreference] ranks first, instead of the highest `preview()` score.
 */
private fun resolveUseAction(goal: AiGoal.UseAction, state: GameState, entityId: EntityId, cat: Catalog): AiDecision? {
    val entity = state.byId[entityId] ?: return null
    val faction = entity.actor?.faction

    val targetRelation = goal.targetRelation
    val pinnedActionId = goal.actionId
    val candidates = mutableListOf<Pair<ActionId, ActionCtx>>()
    for (actionId in entity.allActions(cat)) {
        if (pinnedActionId != null && actionId != pinnedActionId) continue
        val def = cat.actionDef(actionId)
        if (goal.category != null && categoryOf(def, faction, cat) != goal.category) continue
        for (ctx in candidateContexts(state, entityId, def, cat)) {
            if (canPerform(state, entityId, def, ctx, cat).isNotEmpty()) continue
            if (targetRelation != null && !matchesRelation(state, ctx, faction, targetRelation)) continue
            candidates += actionId to ctx
        }
    }
    val (actionId, ctx) = candidates.maxByOrNull { (_, ctx) -> preferenceScore(goal.targetPreference, ctx, state, cat) } ?: return null
    return AiDecision(actionId, ctx, score = 0)
}

/**
 * Real bug found live: an archer with a `category: Damage` tier pinned to its own save-then-damage
 * arrow ("roll a Dex save, deal damage on fail" — the exact shape Bleed-style content already uses
 * everywhere) never fired it, silently falling through to a lower "retreat" tier instead, every
 * turn. `def.effects` only ever holding [EffectTemplate.RollSave] at the top level (the actual
 * `DealDamage`/`ApplyStatus` live nested in [EffectTemplate.RollSave.onSuccess]/`.onFail`) meant
 * every check below only ever saw the RollSave wrapper, never what's inside it. Flattening a save's
 * branches into the scanned list first — same recursion [de.jackbeback.pocketquest.ui.describeEffects]
 * and [de.jackbeback.pocketquest.core.content.CatalogValidator]'s own `checkEffectTemplate` already
 * do for RollSave — fixes every category, not just Damage: Bloody Slice/Shield Bash/Big Swing's own
 * "on fail: apply Bleed" was equally invisible to the Buff/Debuff branch below.
 */
private fun List<EffectTemplate>.flattenSaveBranches(): List<EffectTemplate> = flatMap { effect ->
    when (effect) {
        is EffectTemplate.RollSave -> listOf(effect) + effect.onSuccess.flattenSaveBranches() + effect.onFail.flattenSaveBranches()
        else -> listOf(effect)
    }
}

/** Damage/Heal are derivable straight from effect kinds; Buff/Debuff need [de.jackbeback.pocketquest.core.model.StatusDef.beneficial] plus the action's own target faction compared against the caster's, to tell "buffing my own side" from "debuffing the other side." Content that's beneficial-but-targets-the-enemy (or the reverse) doesn't cleanly fit either bucket and returns null rather than guessing. */
private fun categoryOf(def: ActionDef, casterFaction: Faction?, cat: Catalog): AiActionCategory? {
    val effects = def.effects.flattenSaveBranches()
    if (effects.any { it is EffectTemplate.DealDamage || it is EffectTemplate.RollAttack }) return AiActionCategory.Damage
    if (effects.any { it is EffectTemplate.Heal }) return AiActionCategory.Heal
    val applyStatus = effects.filterIsInstance<EffectTemplate.ApplyStatus>().firstOrNull() ?: return null
    val beneficial = cat.statuses[applyStatus.status]?.beneficial ?: true
    val targetFaction = def.targeting.filter.faction
    val targetsOwnSide = targetFaction == null || targetFaction == casterFaction
    return when {
        beneficial && targetsOwnSide -> AiActionCategory.BuffAlly
        !beneficial && !targetsOwnSide -> AiActionCategory.DebuffEnemy
        else -> null
    }
}

/**
 * Requires EVERY entity [ctx] would actually hit to match [relation] relative to [casterFaction] —
 * not just one of them. A candidate that clips even one wrong-side entity (an AoE catching an ally
 * standing next to the intended enemy target, say) is rejected outright rather than accepted because
 * most of its targets are fine; `resolveUseAction`'s caller has no way to partially perform an
 * action against a subset of its own resolved target list, so "mostly legal" isn't actually an
 * option here. `ctx.targets` empty (a Point/Direction/Path-mode ctx, none of which
 * `candidateContexts` currently enumerates, or a legitimately targetless effect) trivially passes —
 * nothing to object to.
 */
private fun matchesRelation(state: GameState, ctx: ActionCtx, casterFaction: Faction?, relation: AiTargetRelation): Boolean =
    ctx.targets.all { targetId ->
        val targetFaction = state.byId[targetId]?.actor?.faction
        when (relation) {
            AiTargetRelation.EnemyOnly -> targetFaction != casterFaction
            AiTargetRelation.AllyOnly -> targetFaction == casterFaction
        }
    }

private fun preferenceScore(preference: AiTargetPreference, ctx: ActionCtx, state: GameState, cat: Catalog): Int {
    val casterPos = state.byId[ctx.caster]?.pos
    val targetPos = ctx.point
    val targetEntity = ctx.targets.firstOrNull()?.let { state.byId[it] }
    return when (preference) {
        AiTargetPreference.LowestHpPercent -> targetEntity?.let { -(hpPercent(it, cat) ?: 100) } ?: Int.MIN_VALUE
        AiTargetPreference.HighestHpPercent -> targetEntity?.let { hpPercent(it, cat) ?: 0 } ?: Int.MIN_VALUE
        AiTargetPreference.Nearest -> if (casterPos != null && targetPos != null) -casterPos.chebyshevDistanceTo(targetPos) else Int.MIN_VALUE
        AiTargetPreference.Farthest -> if (casterPos != null && targetPos != null) casterPos.chebyshevDistanceTo(targetPos) else Int.MIN_VALUE
        // Binary, not a distance/percent metric — a concentrating target outranks a non-concentrating
        // one, ties (multiple concentrating candidates, or none at all) broken arbitrarily by
        // maxByOrNull's stable "first wins" order, same as every other preference already does.
        AiTargetPreference.Concentrating -> if (targetEntity?.concentrating != null) 1 else 0
    }
}

/**
 * The genuinely new decision kinds — not `preview()`-scored picks. [toward]`=false` (Retreat) moves
 * to whichever reachable tile is FARTHEST from the nearest enemy — pure straight-line ranking is
 * fine here, "farther" doesn't need to detour around anything. [toward]`=true` (Approach) instead
 * follows an actual pathfound route toward the enemy (see [approachDestination]) rather than ranking
 * reachable tiles by straight-line distance — a wall between the two can make a dead-end tile look
 * "closest" by Chebyshev distance while being no closer at all along any walkable route, which
 * pinned the AI against the wall and made it alternate one tile down/one tile up forever (found
 * live). Both use the entity's own Path-mode move action exactly as a human's Move works
 * (`ActionCtx.point` = destination, `canPerform`/`perform` resolve the actual route). Returns null
 * if there's no enemy to react to, no move action, no route exists at all, or the destination is
 * where it already is (a no-op move isn't a decision — falls through to the next tier instead).
 */
private fun resolveMoveRelativeToNearestEnemy(state: GameState, entityId: EntityId, cat: Catalog, toward: Boolean): AiDecision? {
    val entity = state.byId[entityId] ?: return null
    val pos = entity.pos ?: return null
    val faction = entity.actor?.faction

    val nearestEnemy = nearestEnemyPos(state, pos, faction) ?: return null

    val moveActionId = entity.allActions(cat).firstOrNull { cat.actionDef(it).targeting.mode == TargetMode.Path } ?: return null
    // Budget must mirror `legalTargets`' own Path-mode formula exactly (`minOf(maxRange,
    // remainingMovement)`) — not reinvent it from the archetype's flat `speedTiles` baseline. A move
    // action's authored `range` is itself a ceiling (same as any other action), so plenty of
    // movement left can still be capped short by a small range; using the flat baseline instead of
    // whatever's actually LEFT this turn let the AI aim at a destination `canPerform` would always
    // reject, returning null every turn no matter how much closer it should be able to get (found
    // live: a goblin whose move action's range was smaller than its speed never moved at all, since
    // every candidate destination past that range was rejected). docs/55-movement-resource-refactor.md:
    // `resources.movement` (tiles remaining THIS turn) replaces `resources.ap` here — same shape,
    // separate pool, not a reversion to the flat-baseline bug this comment describes.
    val moveDef = cat.actionDef(moveActionId)
    val budget = minOf(rangeInTiles(moveDef.targeting.range), entity.resources?.movement ?: 0)
    val destination = if (toward) {
        approachDestination(pos, nearestEnemy, budget, state)
    } else {
        val reachable = reachableTiles(pos, budget, state.map, state.blockingOccupancy, state.openGates)
        (reachable + pos).maxByOrNull { it.chebyshevDistanceTo(nearestEnemy) }
    } ?: return null
    if (destination == pos) return null

    val ctx = ActionCtx(entityId, targets = emptyList(), point = destination)
    if (canPerform(state, entityId, moveDef, ctx, cat).isNotEmpty()) return null
    return AiDecision(moveActionId, ctx, score = 0)
}

private val ADJACENT_OFFSETS = listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0, -1 to -1, -1 to 1, 1 to -1, 1 to 1)

/**
 * Finds the cheapest actual route (via [findPath], which already respects walls/`WallEdge`/
 * occupancy) from [pos] to any tile genuinely adjacent to [target] — [target]'s own tile is always
 * occupied by the enemy itself, never a legal destination — then returns the farthest point along
 * that route [budget] can afford this turn. "Adjacent" requires `canCross(candidate, target)`, not
 * just Chebyshev distance 1: a tile can sit right next to the enemy by coordinates alone while a
 * wall still blocks the actual step between them, which is exactly the tile the AI started this
 * calculation pinned against — treating it as "already adjacent" made [findPath] return the trivial
 * zero-cost `from == to` route and the AI kept re-selecting whichever wall-adjacent tile it already
 * occupied instead of the real detour. Null if no genuinely adjacent tile has any route at all
 * (fully walled off).
 */
private fun approachDestination(pos: GridPos, target: GridPos, budget: Int, state: GameState): GridPos? {
    val route = ADJACENT_OFFSETS
        .map { (dc, dr) -> GridPos(target.col + dc, target.row + dr) }
        .filter { state.map.inBounds(it) && state.map.canCross(it, target, state.openGates) }
        .mapNotNull { findPath(pos, it, state.map, state.blockingOccupancy, openGates = state.openGates) }
        .minByOrNull { it.pathCost(state.map) } ?: return null

    var spent = 0
    var reached: GridPos? = null
    for (step in route) {
        val stepCost = state.map.moveCost(step)
        if (spent + stepCost > budget) break
        spent += stepCost
        reached = step
    }
    return reached
}

/**
 * docs/48-gates-and-wander-ai.md: [AiGoal.Wander] — pick a random reachable tile within this
 * turn's move budget, same budget formula [resolveMoveRelativeToNearestEnemy] uses. Returns null
 * (falls through to [defaultScoredChoice], "nothing legal, pass the turn") when fully boxed in —
 * `reachableTiles` empty — or when no Path-mode move action exists at all.
 */
private fun resolveWander(state: GameState, entityId: EntityId, cat: Catalog): AiDecision? {
    val entity = state.byId[entityId] ?: return null
    val pos = entity.pos ?: return null

    val moveActionId = entity.allActions(cat).firstOrNull { cat.actionDef(it).targeting.mode == TargetMode.Path } ?: return null
    val moveDef = cat.actionDef(moveActionId)
    val budget = minOf(rangeInTiles(moveDef.targeting.range), entity.resources?.movement ?: 0)

    val candidates = reachableTiles(pos, budget, state.map, state.blockingOccupancy, state.openGates).toList()
    if (candidates.isEmpty()) return null
    val destination = candidates[wanderIndex(state.version, entityId, candidates.size)]

    val ctx = ActionCtx(entityId, targets = emptyList(), point = destination)
    if (canPerform(state, entityId, moveDef, ctx, cat).isNotEmpty()) return null
    return AiDecision(moveActionId, ctx, score = 0)
}

private const val WANDER_SPLITMIX64_GAMMA = 0x9E3779B97F4A7C15UL
private const val WANDER_SPLITMIX64_MIX1 = 0xBF58476D1CE4E5B9UL
private const val WANDER_SPLITMIX64_MIX2 = 0x94D049BB133111EBUL

/**
 * A deterministic pseudo-random index in `0 until bound`, seeded from ([version], [entityId]) —
 * deliberately NOT [de.jackbeback.pocketquest.core.model.GameState.rng]: `chooseAction` is a pure
 * `GameState -> AiDecision?` function with no way to persist an advanced `RngState.calls` counter
 * back onto the caller's state, so reusing `rng` here would pick the same tile every call until
 * some unrelated dice roll happened to advance it — reading as a beast frozen in place, not
 * wandering. `GameState.version` already changes on every applied effect (each hop of movement
 * included), so successive turns naturally see a different seed with zero plumbing changes to
 * `chooseAction`/`resolveGoal`/any call site. Same splitmix64-style bit-mixing technique
 * `core/rules/Dice.kt`'s private `rngFor` uses (reimplemented here, not shared — that one is
 * private to its own file) — avoids a biased low-bit modulo pick off a raw XOR.
 */
private fun wanderIndex(version: Long, entityId: EntityId, bound: Int): Int {
    var z = (version.toULong() xor entityId.raw.toULong()) + WANDER_SPLITMIX64_GAMMA
    z = (z xor (z shr 30)) * WANDER_SPLITMIX64_MIX1
    z = (z xor (z shr 27)) * WANDER_SPLITMIX64_MIX2
    z = z xor (z shr 31)
    return (z % bound.toULong()).toInt()
}
