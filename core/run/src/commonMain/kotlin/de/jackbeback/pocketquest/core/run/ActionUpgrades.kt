package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.rules.action.appliesTo
import de.jackbeback.pocketquest.core.rules.action.applyTo
import de.jackbeback.pocketquest.core.rules.rollRange

/**
 * docs/59-action-upgrades.md: the one deterministic naming rule both `PartyMember.toEntity`
 * (builds `Entity.actionOverrides`) and [effectiveCatalog] (builds the synthetic `ActionDef` those
 * overrides point at) derive from independently — kept as a single shared function specifically so
 * the two can never drift apart into a dangling id.
 */
internal fun upgradedActionId(member: MemberId, base: ActionId): ActionId = ActionId("__upgraded__${member.raw}__${base.raw}")

/**
 * docs/59-action-upgrades.md: materializes every party member's `actionPatches` into a real,
 * synthetic `ActionDef` (patches folded onto the base def in the order they were earned), merged
 * into an augmented `Catalog` — the same "temp catalog with synthetic entries" trick
 * `:designer`'s ActionPanel Try Out already uses. Every existing `cat.actionDef(id)` call site
 * downstream (Perform, CanPerform, ChooseAction, the action bar, describeEffects...) keeps working
 * completely unchanged, since it's just a bigger map; the resolver never needs to know upgrades
 * exist as a concept. Returns [base] itself, unmodified, when no party member has any patches —
 * the overwhelmingly common case, not worth allocating a new Catalog for.
 */
fun RunState.effectiveCatalog(base: Catalog): Catalog {
    val synthetic = party.flatMap { member ->
        member.actionPatches.map { (baseId, patches) ->
            val syntheticId = upgradedActionId(member.memberId, baseId)
            val patchedDef = patches.fold(base.actionDef(baseId)) { def, patch -> patch.applyTo(def) }
            syntheticId to patchedDef.copy(id = syntheticId)
        }
    }.toMap()
    if (synthetic.isEmpty()) return base
    return base.copy(actions = base.actions + synthetic)
}

/**
 * docs/59-action-upgrades.md: both a bare generic [ActionPatch] and an authored `ActionUpgradeDef`
 * resolve to one of these before ever reaching the screen — name/description are pre-resolved so
 * `UpgradeNodeScreen` never needs to know which kind of pool it's showing.
 */
data class UpgradeOption(val name: String, val description: String, val patches: List<ActionPatch>)

/** docs/59-action-upgrades.md's generic verb pool — every entry gets its own `appliesTo` filter (`ActionPatching.kt`) before ever being offered, so an inapplicable verb (e.g. IncreaseRange on a Melee action) is silently skipped rather than shown as a dead choice. */
private val GENERIC_UPGRADE_POOL: List<ActionPatch> = listOf(
    ActionPatch.IncreaseDamage(2),
    ActionPatch.ReduceCost(1),
    ActionPatch.IncreaseRange(1),
    ActionPatch.IncreaseTargets(1),
    ActionPatch.WidenArea(1),
    ActionPatch.IncreasePushDistance(1),
    ActionPatch.IncreaseHits(1),
)

/**
 * Every upgrade [actionId] could legally roll right now — generic verbs filtered by their own
 * `appliesTo`, plus every authored `ActionUpgradeDef` pointed at this action. Exposed separately
 * from [offerUpgradeOptions] so a future "re-roll" or "what's even possible" UI doesn't need its
 * own RNG-consuming call.
 */
fun candidateUpgrades(actionId: ActionId, cat: Catalog): List<UpgradeOption> {
    val def = cat.actionDef(actionId)
    val generic = GENERIC_UPGRADE_POOL.filter { it.appliesTo(def) }.map { UpgradeOption(describeGenericPatch(it), "", listOf(it)) }
    val authored = cat.actionUpgrades.values.filter { it.actionId == actionId }.map { UpgradeOption(it.name, it.description, it.patches) }
    return generic + authored
}

/** docs/59-action-upgrades.md's player-facing name for a generic verb — the authored pool already carries its own `ActionUpgradeDef.name` instead. */
private fun describeGenericPatch(patch: ActionPatch): String = when (patch) {
    is ActionPatch.IncreaseDamage -> "+${patch.flat} Damage"
    is ActionPatch.ReduceCost -> "-${patch.by} AP Cost"
    is ActionPatch.IncreaseRange -> "+${patch.tiles} Tile Range"
    is ActionPatch.IncreaseTargets -> "+${patch.n} Target${if (patch.n != 1) "s" else ""}"
    is ActionPatch.WidenArea -> "Wider Area"
    is ActionPatch.IncreasePushDistance -> "+${patch.tiles} Push"
    is ActionPatch.AppendStatusOnHit -> patch.status.raw // authored-only in practice; never drawn from GENERIC_UPGRADE_POOL
    is ActionPatch.IncreaseHits -> "+${patch.n} Hit${if (patch.n != 1) "s" else ""}"
}

/**
 * Mirrors `Shop.kt`'s `offerShopVisit` shape exactly — sample-without-replacement from
 * [candidateUpgrades], returning the advanced [RngState] alongside the result so the caller threads
 * it back into `RunState.rng` the same way `ShopNodeScreen` already does.
 */
fun offerUpgradeOptions(actionId: ActionId, cat: Catalog, rng: RngState, n: Int = 3): Pair<RngState, List<UpgradeOption>> {
    val remaining = candidateUpgrades(actionId, cat).toMutableList()
    var current = rng
    val offered = mutableListOf<UpgradeOption>()
    repeat(minOf(n, remaining.size)) {
        val (advanced, index) = current.rollRange(0, remaining.size - 1)
        current = advanced
        offered += remaining.removeAt(index)
    }
    return current to offered
}

/** The actual pick — appends onto whatever [actionId] already has for [memberId], no cap (docs/59's own Non-goals). A pure `RunState` transform, same tier as `applyRest`; the caller is responsible for `markVisited()`. */
fun applyUpgrade(run: RunState, memberId: MemberId, actionId: ActionId, option: UpgradeOption): RunState =
    run.copy(
        party = run.party.map { member ->
            if (member.memberId != memberId) {
                member
            } else {
                member.copy(actionPatches = member.actionPatches + (actionId to (member.actionPatches[actionId].orEmpty() + option.patches)))
            }
        },
    )
