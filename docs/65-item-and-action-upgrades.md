# 65 — Item and action upgrades (Forge and Teacher)

**Status: spec, not implemented.** Supersedes the storage and scope decisions of
[59-action-upgrades.md](59-action-upgrades.md) (upgrades keyed per character, items out of scope).
Everything below is a proposal for review; nothing here changes code yet.

## Decided with the user

1. **An upgrade belongs to an item.** Actions are granted by equipped items, so upgrading an action
   changes *that item's* action; upgrading an item changes the item itself (stats, or a new effect).
   The two stay separate features with separate tiles.
2. **Equipped items only, for now.** The player selects an item by tapping it on the Equipment panel.
3. **Costs are configurable in the editor**, per tile, not hard-coded.
4. **An action upgrade is either an enhancement or a replacement.** Enhancement = clean additive upgrade
   (the existing patch vocabulary). Replacement = the action is swapped for an authored variant.
5. **Placement is defined in the editor** (map designer marker zones), not by rules in code.

## Two tiles, two jobs

| | **Forge** (items) | **Teacher** (actions) |
| --- | --- | --- |
| Fiction | A smith improves a piece of gear. | A trainer teaches a technique. |
| Changes | The item: stats or a new effect. | One action *granted by* an item. |
| Offers | Enchant, or one of N affixes. | N lessons: enhancement or replacement. |
| Typical cost | Gold (editor-configurable). | Free by default (editor-configurable). |
| Content | `ItemUpgradeDef` pool (new). | `ActionUpgradeDef` pool (exists, extended). |

Both are `TriggerContent` variants, so the map designer places them like Shop/Rest, and (like Rest)
each tile is single-use unless the author marks it revisitable. This replaces the single
`TriggerContent.Upgrade` tile.

## The shared screen: pick the item first

Both tiles start from the Equipment panel (`EquipmentPanel`), in a selection mode:

- Slots that can take an upgrade here are highlighted; others are dimmed (Forge: any equipped item
  under its cap; Teacher: items that grant at least one upgradeable action).
- Each slot shows upgrade pips for what it already carries, so investment is visible at a glance.
- Tapping a slot opens that item's detail: current stats/actions, then the offers below.
- Every offer shows a before → after preview computed by the real code (`describeModifiers`,
  `describeEffects`), the price if any, and a confirm button. Nothing is committed on selection.

With several party members, the existing character tabs choose whose gear is shown.

## Forge: item upgrades

Two kinds of offer, both authored and capped:

- **Enchant**: +1 level, up to `maxEnchant` (default 3). Each level scales the item's `Add` modifiers
  (generic rule), unless the item authors explicit `enchantSteps` to override it. Price rises per level.
- **Affix**: pick one of `optionCount` (default 3) drawn from the pool for that item's slot. An affix is
  a bundle of `Modifier`s, `damageSteps`/`healSteps`, and optionally a granted `FeatureId`, i.e. the same
  things `ItemDef` already carries. An item holds at most `maxAffixes` (default 2).

```kotlin
@Serializable
data class ItemUpgradeDef(
    val id: ItemUpgradeId,
    val name: String,
    val description: String = "",
    val validSlots: Set<Slot> = emptySet(),   // empty = any slot
    val modifiers: List<Modifier> = emptyList(),
    val damageSteps: List<DamageStep> = emptyList(),
    val healSteps: List<HealStep> = emptyList(),
    val grantsFeature: FeatureId? = null,
)
```

## Teacher: action upgrades

A lesson is an `ActionUpgradeDef` with a *kind* (this extends doc 59's type):

```kotlin
sealed interface ActionUpgradeKind {
    data class Enhance(val patches: List<ActionPatch>) : ActionUpgradeKind   // clean upgrade
    data class Replace(val with: ActionId) : ActionUpgradeKind               // swap for an authored variant
}
```

- **Enhance** reuses doc 59's `ActionPatch` vocabulary and its `appliesTo` rules unchanged.
- **Replace** points at an ordinary, separately authored `ActionDef` ("Shield Bash" → "Shield Slam").
  A replacement is the right tool when the change is a different shape, not a bigger number.
- The generic numeric patches (+damage, −cost, +range…) stay available as small "drill" lessons, but the
  authored pool is what makes a Teacher worth visiting.
- Replacing an action clears the enhancements on it (they were tuned for the old action) and its further
  lessons come from the replacement's own authored pool. An action can be replaced once.
- A lesson may carry a trade-off (e.g. +damage with recoil) simply by authoring both sides in `patches`/the
  variant action; no engine support is needed.

## Where the state lives

Upgrade state moves onto the `ItemInstance`, because the item owns it:

```kotlin
data class ItemInstance(
    val def: ItemId,
    val enchantment: Int = 0,                                   // exists today, unused
    val affixes: List<ItemUpgradeId> = emptyList(),             // new
    val actionPatches: Map<ActionId, List<ActionPatch>> = emptyMap(),   // new: enhancements to actions this item grants
    val actionReplacements: Map<ActionId, ActionId> = emptyMap(),        // new: base action -> replacement
    /* charges, attuned unchanged */
)
```

- Nothing derivable is stored (AGENTS rule 5): effective stats are computed in `stats()` from
  `ItemDef` + enchantment + affixes; effective actions are materialised into synthetic `ActionDef`s exactly
  as doc 59 does, but built from the equipped items' instances instead of `PartyMember.actionPatches`.
- `Entity.actionOverrides` (base → synthetic) is built from the entity's equipment when the entity is
  created, and `allActions()` substitutes it for **item-granted** actions as well as archetype-innate ones
  (today only innate ones are substituted).
- `PartyMember.actionPatches` / `ChampionRecord.actionPatches` become redundant for item-granted actions
  and are migrated onto the matching item instance (see Migration).

## Consequence the user should confirm: the bag must hold instances

`Inventory` is `List<ItemId>`, so unequipping an upgraded item would silently drop its upgrades
(a breaking AGENTS rule 7 case). Options:

- **A. Change `Inventory`/stash to `List<ItemInstance>`** (recommended). Upgrades follow the item through
  bag, stash, shop and loot. Needs a snapshot migration (old saves hold plain ids).
- B. Refuse to unequip an upgraded item. No migration, but the player can never swap gear after investing.

## Archetype-innate actions

Today a Warrior's four actions are listed on the archetype, not granted by an item, so they have no item to
upgrade. Proposal: move each player archetype's signature kit onto its starting gear (a sword that grants the
sword actions, a shield that grants Shield Up/Bash) through the existing `grantsFeature`, and keep the
archetype-innate path only for monsters and a character's basic actions (Move, basic attack). This is a
content change, done in the editor, and is what makes "the action lives on the item" true for everyone.

## Editor configuration

Everything configurable lives in content, none of it in code:

- `TriggerContent.Forge(...)` and `TriggerContent.Teacher(...)`: `title`, `flavor`, `optionCount`,
  price fields (`enchantBaseCost`, `enchantCostPerLevel`, `affixCost`, `lessonCost`; all default 0 for
  the Teacher), `maxEnchant`, `maxAffixes`, `maxLessonsPerAction`, `allowReplace`, `repeatable`.
- Pools: `ItemUpgradeDef` and `ActionUpgradeDef` get designer panels (the latter exists).
- `CatalogValidator`: every `ActionUpgradeDef` must reference an action that some item can grant; every
  `Replace` target must exist; an `Enhance` patch must satisfy `appliesTo` the action (as doc 59 recommends).

## Interest, in one paragraph

Three different decisions instead of one random bump: *which item to invest in* (the Equipment panel makes
it visible), *what kind of change* (a stronger version, a different one, or a new property), and *what it
costs* (gold competing with the Shop). The caps keep builds specialised rather than maxed; authored
trade-off lessons and replacements keep a Teacher from being "+1 damage, again".

## Migration

- `ItemInstance` gains defaulted fields, so old equipment decodes unchanged.
- `PartyMember`/`ChampionRecord.actionPatches` are folded onto the item instance that grants each base
  action during snapshot migration; patches whose action no equipped item grants are dropped, and that
  drop is recorded (not silent).
- `TriggerContent.Upgrade` maps to `Teacher` with a legacy "random generic lessons" pool so existing
  maps keep working until they are re-authored.

## Open

1. Confirm bag-holds-instances (option A above).
2. Do player archetypes' signature actions move onto their starting items (content task), as proposed?
3. Replace semantics as written (clears enhancements, once per action), or should enhancements that still
   apply survive a replacement?
4. Does an upgraded item keep its upgrades through the Shop (sell/rebuy)? Proposed: yes, and the sell price
   rises with upgrades.
