package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Slot {
    MainHand, OffHand, Armor, Helm, Ring1, Ring2, Amulet,
    // Added with the equipment screen (a paper-doll layout needs a slot per visible body part).
    // Appended, never reordered: old saves and catalogs only name the slots above, and an empty
    // slot is simply an absent map entry, so nothing needs migrating.
    Cloak, Gloves, Legs, Boots,
}

/**
 * Carries only a reference to its [ItemDef] plus instance state — not a
 * modifier list. See [ModifierSource] for why.
 */
@Serializable
data class ItemInstance(
    val def: ItemId,
    /** docs/65: Forge enchant level; scales the item's `Add` modifiers in `stats()` (derived, never stored as modifiers). */
    val enchantment: Int = 0,
    val charges: Int? = null,
    val attuned: Boolean = false,
    /** docs/65: Forge affixes picked for this item, in the order they were taken. */
    val affixes: List<ItemUpgradeId> = emptyList(),
    /** docs/65: Teacher enhancements, keyed by the base action this item grants (additive, earned order). */
    val actionPatches: Map<ActionId, List<ActionPatch>> = emptyMap(),
    /** docs/65: Teacher replacements, base action granted by this item -> authored variant. At most one per base action. */
    val actionReplacements: Map<ActionId, ActionId> = emptyMap(),
) {
    /** One point per enchant level, affix, action enhancement and replacement — drives the sell-price bonus and the upgrade pips. */
    val upgradeCount: Int
        get() = enchantment + affixes.size + actionPatches.values.sumOf { it.size } + actionReplacements.size
}

@Serializable
data class Equipment(val slots: Map<Slot, ItemInstance> = emptyMap()) {
    companion object { val EMPTY = Equipment() }
}

/**
 * One shared pool per run, not per-member (docs/13-encounters-and-events.md). Capacity (STR-bound)
 * is enforced at the call site that adds an item, not modeled as a stored field here. Lives in
 * `:core:model` (moved from `:core:run`, docs/47-inventory-screen.md) so `:core:meta`'s own
 * between-runs `MetaState.stash` can reuse the exact same shape without `:core:meta` depending on
 * `:core:run`.
 */
@Serializable
data class Inventory(val items: List<ItemInstance> = emptyList()) {
    /** Adds a plain, un-upgraded copy of [id]. */
    fun plus(id: ItemId): Inventory = copy(items = items + ItemInstance(id))
    fun plus(instance: ItemInstance): Inventory = copy(items = items + instance)

    /** Removes exactly one copy equal to [instance]; unchanged when none matches. */
    fun minus(instance: ItemInstance): Inventory {
        val index = items.indexOf(instance)
        return if (index < 0) this else copy(items = items.filterIndexed { i, _ -> i != index })
    }

    /** First copy of [id], preferring the least-upgraded one so a plain "use/sell" never burns an enchanted copy by accident. */
    fun firstOf(id: ItemId): ItemInstance? = items.filter { it.def == id }.minByOrNull { it.upgradeCount }

    companion object {
        fun ofIds(ids: List<ItemId>) = Inventory(ids.map { ItemInstance(it) })
    }
}
