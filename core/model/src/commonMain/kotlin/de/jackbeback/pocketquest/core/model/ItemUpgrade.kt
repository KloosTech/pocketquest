package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/**
 * docs/65-item-and-action-upgrades.md: one Forge offer — a bundle of the same things an [ItemDef]
 * itself carries, attached to a specific [ItemInstance] as an affix. [validSlots] empty = any slot.
 */
@Serializable
data class ItemUpgradeDef(
    val id: ItemUpgradeId,
    val name: String,
    val description: String = "",
    val validSlots: Set<Slot> = emptySet(),
    val modifiers: List<Modifier> = emptyList(),
    val damageSteps: List<DamageStep> = emptyList(),
    val healSteps: List<HealStep> = emptyList(),
    val grantsFeature: FeatureId? = null,
)

/**
 * docs/65: every modifier an [ItemInstance] contributes at its current upgrade level, in a fixed order —
 * the item's own, with each `Add` grown by one point of magnitude per enchant level, then its affixes'.
 * Derived on demand (nothing here is stored on the instance), shared by `stats()` so the Forge preview and
 * the real stat derivation cannot disagree.
 */
fun ItemInstance.effectiveModifiers(cat: Catalog): List<Modifier> {
    val base = cat.itemDef(def).modifiers.map { m ->
        if (m is Modifier.Add && enchantment > 0) m.copy(value = m.value + enchantment * (if (m.value < 0) -1 else 1)) else m
    }
    return base + affixes.flatMap { cat.itemUpgrades[it]?.modifiers.orEmpty() }
}

/** Features granted by the item itself plus any affix, in order. */
fun ItemInstance.grantedFeatures(cat: Catalog): List<FeatureId> =
    listOfNotNull(cat.items[def]?.grantsFeature) + affixes.mapNotNull { cat.itemUpgrades[it]?.grantsFeature }

/** Base actions this instance grants through its features — what a Teacher can teach it about. */
fun ItemInstance.grantedActionIds(cat: Catalog): List<ActionId> =
    grantedFeatures(cat).flatMap { cat.featureDef(it).grantsActions }.distinct()
