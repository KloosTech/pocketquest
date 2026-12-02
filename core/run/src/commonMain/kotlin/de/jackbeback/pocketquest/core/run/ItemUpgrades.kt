package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.Modifier
import de.jackbeback.pocketquest.core.model.effectiveModifiers
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.ItemInstance
import de.jackbeback.pocketquest.core.model.ItemUpgradeDef
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.model.grantedActionIds
import de.jackbeback.pocketquest.core.rules.action.appliesTo
import de.jackbeback.pocketquest.core.rules.rollRange

/**
 * docs/65-item-and-action-upgrades.md: the Forge and the Teacher both operate on one *equipped*
 * [ItemInstance]. Everything here is a pure `RunState` transform; the screen only picks and previews.
 */
sealed interface UpgradeRejection {
    data class NotEnoughGold(val need: Int, val have: Int) : UpgradeRejection
    data class NothingEquipped(val member: MemberId, val slot: Slot) : UpgradeRejection
    data class AtCap(val what: String) : UpgradeRejection
}

sealed interface UpgradeResult {
    data class Applied(val run: RunState) : UpgradeResult
    data class Rejected(val reasons: List<UpgradeRejection>) : UpgradeResult
}

// -------------------------------------------------------------------------------------------------
// Forge
// -------------------------------------------------------------------------------------------------

sealed interface ForgeOffer {
    val cost: Int

    /** +1 enchant level: stronger `Add` modifiers, +1 damage on the item's damaging actions. */
    data class Enchant(val toLevel: Int, override val cost: Int) : ForgeOffer

    data class Affix(val def: ItemUpgradeDef, override val cost: Int) : ForgeOffer
}

fun enchantCost(content: TriggerContent.Forge, currentLevel: Int): Int = content.enchantBaseCost + content.enchantCostPerLevel * currentLevel

/**
 * Whether the item can take another enchant level here — under the cap, and the level would actually do
 * something (a stat bonus to grow, or a damaging action to sharpen). A dead offer is never shown.
 */
fun canEnchant(instance: ItemInstance, content: TriggerContent.Forge, cat: Catalog): Boolean =
    instance.enchantment < content.maxEnchant && enchantHasEffect(instance, cat)

private fun enchantHasEffect(instance: ItemInstance, cat: Catalog): Boolean {
    if (instance.effectiveModifiers(cat).any { it is Modifier.Add }) return true
    return instance.grantedActionIds(cat).any { ActionPatch.IncreaseDamage(1).appliesTo(cat.actionDef(instance.actionReplacements[it] ?: it)) }
}

/** Affixes this item could still roll: right slot, not already carried, below the cap. */
fun candidateAffixes(slot: Slot, instance: ItemInstance, content: TriggerContent.Forge, cat: Catalog): List<ItemUpgradeDef> {
    if (instance.affixes.size >= content.maxAffixes) return emptyList()
    return cat.itemUpgrades.values.filter { it.id !in instance.affixes && (it.validSlots.isEmpty() || slot in it.validSlots) }
}

/**
 * The offers for one item: its enchant step (when under the cap) plus up to [TriggerContent.Forge.optionCount]
 * affixes, sampled without replacement like `offerShopVisit`. Returns the advanced [RngState] so the caller
 * threads it back into the run. Empty means the item is fully upgraded here.
 */
fun forgeOffers(slot: Slot, instance: ItemInstance, content: TriggerContent.Forge, cat: Catalog, rng: RngState): Pair<RngState, List<ForgeOffer>> {
    val offers = mutableListOf<ForgeOffer>()
    if (canEnchant(instance, content, cat)) offers += ForgeOffer.Enchant(instance.enchantment + 1, enchantCost(content, instance.enchantment))
    val remaining = candidateAffixes(slot, instance, content, cat).toMutableList()
    var current = rng
    repeat(minOf(content.optionCount, remaining.size)) {
        val (advanced, index) = current.rollRange(0, remaining.size - 1)
        current = advanced
        offers += ForgeOffer.Affix(remaining.removeAt(index), content.affixCost)
    }
    return current to offers
}

/** The instance as it would be after taking [offer] — the single source for both the preview and [applyForgeOffer]. */
fun ItemInstance.afterForge(offer: ForgeOffer): ItemInstance = when (offer) {
    is ForgeOffer.Enchant -> copy(enchantment = offer.toLevel)
    is ForgeOffer.Affix -> copy(affixes = affixes + offer.def.id)
}

fun applyForgeOffer(run: RunState, memberId: MemberId, slot: Slot, offer: ForgeOffer): UpgradeResult =
    applyToEquipped(run, memberId, slot, offer.cost) { it.afterForge(offer) }

// -------------------------------------------------------------------------------------------------
// Teacher
// -------------------------------------------------------------------------------------------------

/** Lessons one item action can currently learn — generic verbs that apply, authored lessons for the base or its replacement, and replacements. */
fun lessonCandidates(base: ActionId, instance: ItemInstance, content: TriggerContent.Upgrade, cat: Catalog): List<UpgradeOption> {
    val taken = instance.actionPatches[base].orEmpty().size + (if (base in instance.actionReplacements) 1 else 0)
    if (taken >= content.maxLessonsPerAction) return emptyList()
    val current = instance.actionReplacements[base] ?: base
    val def = cat.actionDef(current)
    val generic = genericUpgradePool().filter { it.appliesTo(def) }.map { UpgradeOption(describeGenericPatch(it), "", listOf(it)) }
    val authored = cat.actionUpgrades.values
        .filter { it.actionId == base || it.actionId == current }
        .filter { it.replaceWith == null || (content.allowReplace && base !in instance.actionReplacements) }
        .map { UpgradeOption(it.name, it.description, it.patches, it.replaceWith) }
    return generic + authored
}

/** Sampled like [offerUpgradeOptions], but against one item's own state. */
fun lessonOffers(base: ActionId, instance: ItemInstance, content: TriggerContent.Upgrade, cat: Catalog, rng: RngState): Pair<RngState, List<UpgradeOption>> {
    val remaining = lessonCandidates(base, instance, content, cat).toMutableList()
    var current = rng
    val offered = mutableListOf<UpgradeOption>()
    repeat(minOf(content.optionCount, remaining.size)) {
        val (advanced, index) = current.rollRange(0, remaining.size - 1)
        current = advanced
        offered += remaining.removeAt(index)
    }
    return current to offered
}

/** The instance as it would be after learning [option] for [base]. */
fun ItemInstance.afterLesson(base: ActionId, option: UpgradeOption): ItemInstance = when {
    option.replaceWith != null -> copy(actionReplacements = actionReplacements + (base to option.replaceWith))
    else -> copy(actionPatches = actionPatches + (base to (actionPatches[base].orEmpty() + option.patches)))
}

fun applyLesson(run: RunState, memberId: MemberId, slot: Slot, base: ActionId, option: UpgradeOption, content: TriggerContent.Upgrade): UpgradeResult =
    applyToEquipped(run, memberId, slot, content.lessonCost) { it.afterLesson(base, option) }

/** Base actions the item grants that could still learn something here. */
fun teachableActions(instance: ItemInstance, content: TriggerContent.Upgrade, cat: Catalog): List<ActionId> =
    instance.grantedActionIds(cat).filter { lessonCandidates(it, instance, content, cat).isNotEmpty() }

private fun applyToEquipped(run: RunState, memberId: MemberId, slot: Slot, cost: Int, transform: (ItemInstance) -> ItemInstance): UpgradeResult {
    val member = run.party.first { it.memberId == memberId }
    val instance = member.equipment.slots[slot] ?: return UpgradeResult.Rejected(listOf(UpgradeRejection.NothingEquipped(memberId, slot)))
    if (run.gold < cost) return UpgradeResult.Rejected(listOf(UpgradeRejection.NotEnoughGold(cost, run.gold)))
    val updatedMember = member.copy(equipment = member.equipment.copy(slots = member.equipment.slots + (slot to transform(instance))))
    return UpgradeResult.Applied(run.copy(gold = run.gold - cost, party = run.party.map { if (it.memberId == memberId) updatedMember else it }))
}
