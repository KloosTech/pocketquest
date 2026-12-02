# 59 — Action upgrades (between-run events)

> **Partly superseded by [65-item-and-action-upgrades.md](65-item-and-action-upgrades.md) (spec):** upgrades will be stored on the item that grants the action, not per character, and items become upgradeable. What follows is the current implementation.

Lets a run-scoped event offer the player 3 random upgrade choices for one of their own actions —
"upgrade Shield Bash" picks 3 of its available upgrades, the player takes one, Shield Bash is
stronger from then on. Items are explicitly out of scope (user's own call — this is an event-only
feature); upgrades are permanent once picked, with removal/transfer to another action flagged as a
real but separate future feature, not designed around here.

## Decided with the user before implementation

- **Patches, not rewritten ActionDefs, as the stored representation.** A small `ActionPatch` sealed
  type (below) is what actually gets stored per-character — inspectable, and small enough that a
  later "remove this upgrade" or "move it to a different action" event just edits the stored list,
  rather than needing to somehow diff two full `ActionDef`s to figure out what was even added.
- **Hybrid generation**: a small, structurally generic "verb" pool (5 patches below) that works on
  any action whose shape makes it applicable, plus an optional hand-authored bonus pool
  (`ActionUpgradeDef`, a new catalog content type) for actions that deserve a bespoke, non-generic
  upgrade. "3 random" draws from generic-applicable-to-this-action ∪ authored-for-this-action.
- **Event-only, permanent for now.** No item-driven upgrades. No un-upgrade/transfer content yet —
  the storage shape (a plain list of patches per action) is chosen specifically so that's addable
  later without a migration, not because it's designed in now.

## The resolution problem, and why it's NOT "patch applied live everywhere"

`Entity.allActions(cat) = cat.archetype(archetype).actions + grantedActions(cat)` — actions are
derived fresh from the archetype + granted features every time, and every rules/AI/UI call site
that resolves an action just does `cat.actionDef(someId)` with no per-caster context at all (`Perform.kt`,
`CanPerform.kt`, `ChooseAction.kt`, the action bar, `describeEffects`, `preview`... dozens of sites).
Making every one of those patch-aware would mean threading "whose patches apply" through the entire
resolver — a huge, invasive refactor for what should be a content-layer feature.

Instead: patches get materialized into a real, synthetic `ActionDef` **once**, at the point a
`PartyMember`'s patches and the `Catalog` are both in scope — same "build an augmented `Catalog` and
hand that to normal code" trick already established this session by `ActionPanel.kt`'s Try Out
button (`buildTryOutState`'s `tempCatalog`). Every existing `cat.actionDef(id)` call site then keeps
working completely unchanged, since it's just a bigger map — the resolver has zero awareness
upgrades exist as a concept.

## New model

`core/model/.../ActionPatch.kt` — the generic verb vocabulary. Each variant also owns its own
applicability check, so "pick 3 relevant upgrades" never has to ask a separate question:

```kotlin
@Serializable
sealed interface ActionPatch {
    @Serializable @SerialName("increaseDamage") data class IncreaseDamage(val flat: Int) : ActionPatch
    @Serializable @SerialName("reduceCost") data class ReduceCost(val by: Int = 1) : ActionPatch
    @Serializable @SerialName("increaseRange") data class IncreaseRange(val tiles: Int) : ActionPatch
    @Serializable @SerialName("increaseTargets") data class IncreaseTargets(val n: Int) : ActionPatch
    @Serializable @SerialName("widenArea") data class WidenArea(val n: Int) : ActionPatch
    /** Authored-pool only (see ActionUpgradeDef below) — picking a thematically fitting status needs a human, so this never appears in the generic pool. */
    @Serializable @SerialName("appendStatusOnHit") data class AppendStatusOnHit(val status: StatusId, val stacks: Int = 1, val expiry: Expiry) : ActionPatch
}
```

`fun ActionPatch.appliesTo(def: ActionDef): Boolean` (`core/rules/action/ActionPatching.kt`):
- `IncreaseDamage` — true if `def.effects` (flattened through `RollSave.onSuccess`/`.onFail`, same
  recursion `categoryOf`/`describeEffects` already use) contains a `RollAttack` or `DealDamage`.
- `ReduceCost` — true if `def.cost.apCost - by >= 1` — never floors to 0 (a free action would be
  infinitely repeatable in the same turn, nothing meters "how many casts" the way AP does).
- `IncreaseRange` — true if `def.targeting.range is Range.Tiles` (Melee/SelfRange aren't "range" in
  the sense this verb means — promoting Melee to ranged is a different, much bigger change than
  "a little more range").
- `IncreaseTargets` — true if `def.targeting.shape != Shape.Single` (a Single-shape action's
  `maxTargets` is geometrically capped at 1 regardless of the field's value, so bumping it would be
  a silent no-op).
- `WidenArea` — true if `def.targeting.shape` is `Sphere`/`Cone`/`Line`/`Rect`.

`fun ActionPatch.applyTo(def: ActionDef): ActionDef` (same file) — the actual transform. `IncreaseDamage`
bumps every matching effect it finds (not just the first) — Big Swing's main hit AND its
push-onWallHit bonus both scale, rather than picking one arbitrarily. **`ReduceCost` floors at 1, not
0** — user's explicit call: a 0-AP action is free, and free means infinitely repeatable in the same
turn (nothing meters "how many times" the way AP does), so this verb's own `appliesTo` requires
`def.cost.apCost - by >= 1`, one stricter than the naive "would go negative" check. `IncreaseRange` maps
`Range.Tiles(n) -> Range.Tiles(n + tiles)`. `IncreaseTargets` bumps `targeting.maxTargets`.
`WidenArea` maps `Sphere.radius`/`Cone.length`/`Line.length` up, or grows `Rect` on its longer axis.
`AppendStatusOnHit` appends an `EffectTemplate.ApplyStatus` — onto the action's `RollAttack`'s
implicit "on hit" (i.e. straight into `def.effects`, since a bare `RollAttack` has no separate
hit/miss branch of its own to append into) or into every `RollSave.onFail` branch found, whichever
the action actually has.

`core/model/.../CatalogDefs.kt` (or its own file, matching `GuidePageDef.kt`'s precedent) — the
authored bonus pool, one entry per (action, upgrade) pair:

```kotlin
@Serializable
data class ActionUpgradeDef(
    val id: ActionUpgradeId,
    val actionId: ActionId,
    val name: String,
    val description: String = "",
    val patches: List<ActionPatch>,
)
```

`Catalog.actionUpgrades: Map<ActionUpgradeId, ActionUpgradeDef> = emptyMap()`. `CatalogValidator`
gains one check: `actionId` must exist, and (recommended, not required) each listed `ActionPatch`
should itself satisfy `appliesTo` the referenced action — authoring an upgrade that can never
legally apply is exactly the kind of silent-content-bug `CatalogValidator` exists to catch.

## Storage: `PartyMember`/`ChampionRecord`, `Entity`

`PartyMember.actionPatches: Map<ActionId, List<ActionPatch>> = emptyMap()` (`core/run/RunState.kt`) —
keyed by the **base** action id being upgraded; a member with 2 upgrades on the same action just has
a 2-element list under that key. `ChampionRecord.actionPatches`, identical shape, in `core/meta`.
Same "two pools, no runtime crossover" rule doc47 already established for equipment/inventory:
mid-run only ever touches `PartyMember.actionPatches`; only `RunOutcome.Success` (`RunResolution.kt`,
right alongside the existing equipment/stash write-back) copies it into `ChampionRecord.actionPatches`.
Starting a new run seeds `PartyMember.actionPatches` from the roster's `ChampionRecord`, same as
equipment already does — upgrades earned on a past successful run carry into the next one.

`Entity.actionOverrides: Map<ActionId, ActionId> = emptyMap()` (`core/model/Entity.kt`) — base action
id -> the synthetic upgraded action id materialized for this specific entity. `Entity.allActions(cat)`
(`GrantedActions.kt`) becomes:

```kotlin
fun Entity.allActions(cat: Catalog): List<ActionId> =
    cat.archetype(archetype).actions.map { actionOverrides[it] ?: it } + grantedActions(cat)
```

— an upgraded action *replaces* the base one in the action bar (matches "upgrade Shield Bash," not
"gain a second, better Shield Bash"), while every other entity of the same archetype with no
override keeps seeing the plain base action, completely unaffected.

## Materializing: where the augmented `Catalog` gets built

New `core/run/.../ActionUpgrades.kt`:

```kotlin
/** One synthetic ActionDef per (member, upgraded action) pair, id = "__upgraded__${memberId.raw}__${baseId.raw}" — deterministic and stable across recomposition/save-reload, not regenerated with a fresh random id every time this runs. */
fun RunState.effectiveCatalog(base: Catalog): Catalog {
    val synthetic = party.flatMap { member ->
        member.actionPatches.map { (baseId, patches) ->
            val syntheticId = ActionId("__upgraded__${member.memberId.raw}__${baseId.raw}")
            syntheticId to patches.fold(base.actionDef(baseId)) { def, patch -> patch.applyTo(def) }.copy(id = syntheticId)
        }
    }.toMap()
    if (synthetic.isEmpty()) return base
    return base.copy(actions = base.actions + synthetic)
}
```

`PartyMember.toEntity(cat)` (`PartyMemberEntity.kt`) gains one line: `actionOverrides =
actionPatches.keys.associateWith { ActionId("__upgraded__${memberId.raw}__${it.raw}") }` (only ever
referencing ids that `effectiveCatalog` is guaranteed to have populated on the *same* `RunState` this
member came from — never a dangling id, since both are derived from the same `actionPatches` map in
lockstep).

`RunApp.kt` — the one real call-site change: right where `run` is loaded/updated, shadow `catalog`
with `run?.effectiveCatalog(catalog) ?: catalog` once, before it's threaded to `RunScreen`/`HubScreen`/
everything else. Every existing "pass `catalog` through" call site downstream (`App(...)`,
`startEncounter`, `InventoryScreen`, ...) needs zero changes — they already just take whatever
`Catalog` they're handed.

## `NodeType.Upgrade` — how the player actually picks

`EventDef`/`EventChoice` is a fixed, hand-authored list of choices with fixed `RunEffect`s — no
notion of a *dynamically generated* choice set, which is exactly what "3 random upgrades for
whichever action you pick" needs. This is its own `NodeType`, not a generic `EventChoice`.

**No content pool, no `PinnedContent` case — closer to `Rest` than to `Shop`/`Event`.** A
Combat/Elite/Boss node resolves to a specific `EncounterSpec` from a pool; a Shop node resolves to a
specific `ShopDef`. An Upgrade node has no equivalent "which one" to resolve ahead of time — its
content is generated live, in the screen, from whichever party member/action the player picks right
then. `NodeType.Upgrade` needs no `EncounterPool`/`EventPool`/`ShopPool`-shaped sibling and no
`PinnedContent.Upgrade` case (a campaign author forcing a *specific* upgrade at a *specific* node is
a real but separate future extension, not v1 — flagged in Non-goals below).

```kotlin
enum class NodeType { Combat, Elite, Event, Rest, Shop, Boss, Upgrade }
```

`DEFAULT_NODE_TYPE_WEIGHTS` (`GraphGeneration.kt`) gains `NodeType.Upgrade to 10` — same tier as
`Rest`'s weight, an interesting non-combat beat, not a rare event.

### `:core:run` — generating the 3 options

Mirrors `Shop.kt`'s `offerShopVisit(shop, n, rng): Pair<RngState, List<ShopEntry>>` shape exactly —
sample-without-replacement from a candidate pool, returning the advanced `RngState` alongside the
result so the caller can thread it back into `RunState.rng` the same way `ShopNodeScreen` already
does for `rngAfterShopPick`/`rngAfterOffer`.

```kotlin
/** Both a bare ActionPatch (generic verb) and an authored ActionUpgradeDef resolve to one of these — name/description are pre-resolved so the screen never needs to know which kind it's showing. */
data class UpgradeOption(val name: String, val description: String, val patches: List<ActionPatch>)

private val GENERIC_UPGRADE_POOL: List<ActionPatch> = listOf(
    ActionPatch.IncreaseDamage(2), ActionPatch.ReduceCost(1), ActionPatch.IncreaseRange(1),
    ActionPatch.IncreaseTargets(1), ActionPatch.WidenArea(1),
)

/** Every upgrade [actionId] could legally roll right now — generic verbs filtered by their own `appliesTo`, plus every authored ActionUpgradeDef pointed at this action. Exposed separately from [offerUpgradeOptions] so a future "re-roll" or "show what's even possible" UI doesn't need its own RNG-consuming call. */
fun candidateUpgrades(actionId: ActionId, cat: Catalog): List<UpgradeOption> {
    val def = cat.actionDef(actionId)
    val generic = GENERIC_UPGRADE_POOL.filter { it.appliesTo(def) }.map { UpgradeOption(describeGenericPatch(it), "", listOf(it)) }
    val authored = cat.actionUpgrades.values.filter { it.actionId == actionId }.map { UpgradeOption(it.name, it.description, it.patches) }
    return generic + authored
}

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

/** The actual pick — appends onto whatever this action already has, no cap (see Non-goals). */
fun applyUpgrade(run: RunState, memberId: MemberId, actionId: ActionId, option: UpgradeOption): RunState =
    run.copy(party = run.party.map { member ->
        if (member.memberId != memberId) member
        else member.copy(actionPatches = member.actionPatches + (actionId to (member.actionPatches[actionId].orEmpty() + option.patches)))
    })
```

`fun describeGenericPatch(patch: ActionPatch): String` (`:ui`, alongside `describeEffects` —
display-only, no game logic) turns each generic verb into a short player-facing name: `"+2
Damage"`, `"-1 AP Cost"`, `"+1 Tile Range"`, `"+1 Target"`, `"Wider Area"`.

### `:ui` — `UpgradeNodeScreen`, a 2-step local state machine

Two phases, same "swap the sheet content, keep one screen" shape `ActionDetailsPanel`/the Guide
screen already use (local state, not a nav-stack push):

```kotlin
private data class PickedAction(val memberId: MemberId, val actionId: ActionId)
private sealed interface UpgradeStep {
    data object PickAction : UpgradeStep
    data class PickUpgrade(val picked: PickedAction, val options: List<UpgradeOption>) : UpgradeStep
}
```

1. **Pick an action** — one section per `run.party` member, listing `cat.archetype(member.archetype).actions`
   (excluding the built-in `move`) as tappable rows. Tapping rolls `offerUpgradeOptions(actionId, cat,
   working.rng)`, advances `working` to the returned `RngState`, and moves to `PickUpgrade`.
2. **Pick one of 3** — each `UpgradeOption` as a card (name + description). Tapping calls
   `applyUpgrade(working, picked.memberId, picked.actionId, option)` and calls `onDone(updated.markVisited())`
   — same completion shape every other node screen (`RestNodeScreen`, `ShopNodeScreen`) already uses.

`RunApp.kt`'s `when (node.type)` gains one case, identical shape to `Rest`'s:

```kotlin
NodeType.Upgrade -> UpgradeNodeScreen(run, catalog, onRunUpdated = onRunUpdated)
```

— `onRunUpdated` is called from inside the screen's own step-2 handler with `applyUpgrade(...).markVisited()`,
same "the screen itself owns when it's actually done" responsibility `ShopNodeScreen`'s `onDone`
already has (`markVisited()` is a plain call at the point of completion, not baked into `applyUpgrade`
itself — `applyUpgrade` is a pure `RunState` transform, same tier as `applyRest`).

## Non-goals (v1)

- **No `PinnedContent.Upgrade`** — a campaign author forcing a specific upgrade at a specific node
  (`docs/49-campaign-authoring.md`'s pattern for Combat/Event/Shop) isn't wired up; every Upgrade
  node is procedural, matching `Rest`'s own "no pool, no pinning" simplicity.
- **No un-upgrade / transfer-to-another-action content** — explicitly deferred by the user; the
  patch-list storage shape is chosen so it's addable later without a data migration.
- **No item-driven upgrades** — event-only, per the user's explicit scope call.
- **No advantage/roll-context-scoped verb** (e.g. "advantage on this action's attack rolls") — the
  engine's only roll-bonus primitive (`Modifier.Roll`) is scoped by `RollContext` (attack/save/check),
  not by a specific `ActionId`, so a per-action advantage verb needs a new targeting concept on
  `Modifier.Roll` itself. Flagged as a real gap in the generic pool, not built around here.
- **No cap on how many upgrades one action can stack**, and no re-roll/reject-all-3 option on the
  event — both easy additive follow-ups once the base mechanism exists, not blocking it.
