package de.jackbeback.pocketquest.core.run

import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ActionCost
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActionPatch
import de.jackbeback.pocketquest.core.model.ActionUpgradeDef
import de.jackbeback.pocketquest.core.model.ActionUpgradeId
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Cost
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Equipment
import de.jackbeback.pocketquest.core.model.FeatureDef
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Inventory
import de.jackbeback.pocketquest.core.model.ItemDef
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.ItemInstance
import de.jackbeback.pocketquest.core.model.ItemUpgradeDef
import de.jackbeback.pocketquest.core.model.ItemUpgradeId
import de.jackbeback.pocketquest.core.model.Modifier
import de.jackbeback.pocketquest.core.model.OverworldMapId
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.core.model.Stat
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.rules.action.allActions
import de.jackbeback.pocketquest.core.rules.stat.stats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** docs/65-item-and-action-upgrades.md: upgrades live on the item instance and follow it everywhere. */
class ItemUpgradesTest {

    private val hero = Archetype(
        id = ArchetypeId("hero"), name = "Hero", abilities = AbilityScores(12, 10, 10, 10, 10, 10),
        baseMaxHp = 20, baseAc = 10, speedTiles = 6, baseMaxAp = 2, baseMaxMana = 0,
    )
    private val slash = ActionDef(
        ActionId("slash"), "Slash", Cost(ActionCost.Main, apCost = 1),
        Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single),
        listOf(EffectTemplate.DealDamage(Ref.EachTarget, 4, DamageType.Slashing)),
    )
    private val cleave = slash.copy(id = ActionId("cleave"), name = "Cleave", effects = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 6, DamageType.Slashing)))
    private val swordFeature = FeatureDef(FeatureId("swordFeature"), "Sword", grantsActions = listOf(slash.id))
    private val sword = ItemDef(ItemId("sword"), "Sword", validSlots = setOf(Slot.MainHand), basePrice = 100, grantsFeature = swordFeature.id)
    private val shield = ItemDef(ItemId("shield"), "Shield", validSlots = setOf(Slot.OffHand), modifiers = listOf(Modifier.Add(Stat.ArmorClass, 2)))
    private val keen = ItemUpgradeDef(ItemUpgradeId("keen"), "Keen", modifiers = listOf(Modifier.Add(Stat.Str, 2)))
    private val cat = Catalog(
        archetypes = mapOf(hero.id to hero),
        actions = mapOf(slash.id to slash, cleave.id to cleave),
        features = mapOf(swordFeature.id to swordFeature),
        items = mapOf(sword.id to sword, shield.id to shield),
        itemUpgrades = mapOf(keen.id to keen),
        actionUpgrades = mapOf(
            ActionUpgradeId("up") to ActionUpgradeDef(ActionUpgradeId("up"), slash.id, "Cleave", replaceWith = cleave.id),
        ),
    )

    private fun member(equipment: Equipment) =
        PartyMember(MemberId("m1"), "m1", hero.id, hp = 20, mana = 0, equipment = equipment, controller = Controller.Human)

    private fun run(equipment: Equipment = Equipment.EMPTY, gold: Int = 100, inventory: Inventory = Inventory()) = RunState(
        runId = RunId("r"), seed = 1L, rng = RngState(seed = 1L), act = 1, overworldMap = OverworldMapId("m"),
        partyPos = GridPos(0, 0), party = listOf(member(equipment)), gold = gold, inventory = inventory,
    )

    private fun equipped(item: ItemInstance, slot: Slot = Slot.MainHand) = Equipment(mapOf(slot to item))
    private fun damageOf(def: ActionDef) = (def.effects.single() as EffectTemplate.DealDamage).amount

    @Test
    fun enchantGrowsAddModifiersOneMagnitudePerLevel() {
        val plain = member(equipped(ItemInstance(shield.id), Slot.OffHand)).toEntity(cat).stats(cat).armorClass
        val enchanted = member(equipped(ItemInstance(shield.id, enchantment = 2), Slot.OffHand)).toEntity(cat).stats(cat).armorClass
        assertEquals(12, plain)
        assertEquals(14, enchanted)
    }

    @Test
    fun affixModifiersJoinStatDerivation() {
        val str = member(equipped(ItemInstance(sword.id, affixes = listOf(keen.id)))).toEntity(cat).stats(cat).abilities.str
        assertEquals(14, str)
    }

    @Test
    fun enchantAddsDamageToTheItemsActionAndSubstitutesItInTheBar() {
        val state = run(equipped(ItemInstance(sword.id, enchantment = 2)))
        val entity = state.party.single().toEntity(cat)
        val effective = state.effectiveCatalog(cat)
        val used = entity.allActions(effective).single()
        assertNotEquals(slash.id, used)
        assertEquals(6, damageOf(effective.actionDef(used)))
        assertEquals(4, damageOf(effective.actionDef(slash.id)), "base action untouched")
    }

    @Test
    fun anItemWithNoUpgradesLeavesTheCatalogAlone() {
        val state = run(equipped(ItemInstance(sword.id)))
        assertTrue(cat === state.effectiveCatalog(cat))
        assertEquals(listOf(slash.id), state.party.single().toEntity(cat).allActions(cat))
    }

    @Test
    fun replacementPointsAtTheAuthoredVariantAndKeepsApplicableEnhancements() {
        val instance = ItemInstance(
            sword.id,
            actionPatches = mapOf(slash.id to listOf(ActionPatch.IncreaseDamage(1))),
            actionReplacements = mapOf(slash.id to cleave.id),
        )
        val state = run(equipped(instance))
        val effective = state.effectiveCatalog(cat)
        val used = state.party.single().toEntity(cat).allActions(effective).single()
        assertEquals(7, damageOf(effective.actionDef(used)), "cleave 6 + the earlier +1 still applies")
    }

    @Test
    fun forgeEnchantChargesGoldAndRaisesTheLevel() {
        val content = TriggerContent.Forge(enchantBaseCost = 30, enchantCostPerLevel = 10)
        val before = run(equipped(ItemInstance(sword.id, enchantment = 1)))
        val (_, offers) = forgeOffers(Slot.MainHand, ItemInstance(sword.id, enchantment = 1), content, cat, before.rng)
        val enchant = offers.filterIsInstance<ForgeOffer.Enchant>().single()
        assertEquals(40, enchant.cost)
        val after = applyForgeOffer(before, MemberId("m1"), Slot.MainHand, enchant) as UpgradeResult.Applied
        assertEquals(60, after.run.gold)
        assertEquals(2, after.run.party.single().equipment.slots.getValue(Slot.MainHand).enchantment)
    }

    @Test
    fun forgeRefusesWhenTooPoorAndSaysWhy() {
        val before = run(equipped(ItemInstance(sword.id)), gold = 5)
        val result = applyForgeOffer(before, MemberId("m1"), Slot.MainHand, ForgeOffer.Enchant(1, cost = 30))
        assertEquals(UpgradeRejection.NotEnoughGold(30, 5), assertIs<UpgradeResult.Rejected>(result).reasons.single())
    }

    @Test
    fun forgeOffersRespectCaps() {
        val content = TriggerContent.Forge(maxEnchant = 1, maxAffixes = 1)
        val full = ItemInstance(sword.id, enchantment = 1, affixes = listOf(keen.id))
        assertTrue(forgeOffers(Slot.MainHand, full, content, cat, RngState(1L)).second.isEmpty())
    }

    @Test
    fun teacherLearnsEnhancementAndReplacementOnTheItem() {
        val content = TriggerContent.Upgrade()
        val instance = ItemInstance(sword.id)
        val candidates = lessonCandidates(slash.id, instance, content, cat)
        val replace = candidates.single { it.replaceWith != null }
        val before = run(equipped(instance))
        val after = applyLesson(before, MemberId("m1"), Slot.MainHand, slash.id, replace, content) as UpgradeResult.Applied
        val learned = after.run.party.single().equipment.slots.getValue(Slot.MainHand)
        assertEquals(mapOf(slash.id to cleave.id), learned.actionReplacements)
        assertTrue(lessonCandidates(slash.id, learned, content, cat).none { it.replaceWith != null }, "replace only once")
        assertTrue(lessonCandidates(slash.id, instance, content.copy(allowReplace = false), cat).none { it.replaceWith != null })
    }

    @Test
    fun lessonsStopAtTheCap() {
        val content = TriggerContent.Upgrade(maxLessonsPerAction = 1)
        val taught = ItemInstance(sword.id, actionPatches = mapOf(slash.id to listOf(ActionPatch.IncreaseDamage(1))))
        assertTrue(lessonCandidates(slash.id, taught, content, cat).isEmpty())
    }

    @Test
    fun upgradesFollowTheItemThroughTheBag() {
        val enchanted = ItemInstance(sword.id, enchantment = 2, affixes = listOf(keen.id))
        val start = run(equipped(enchanted))
        val bagged = (unequipToInventory(start, MemberId("m1"), Slot.MainHand, cat) as EquipmentTransactionResult.Applied).run
        assertEquals(listOf(enchanted), bagged.inventory.items)
        val back = (equipFromInventory(bagged, MemberId("m1"), Slot.MainHand, enchanted, cat) as EquipmentTransactionResult.Applied).run
        assertEquals(enchanted, back.party.single().equipment.slots[Slot.MainHand])
    }

    @Test
    fun sellPriceGrowsQuarterPerUpgradePoint() {
        assertEquals(50, sellValue(ItemInstance(sword.id), cat))
        // base value 50; one point = +25% -> 62 (truncated)
        assertEquals(62, sellValue(ItemInstance(sword.id, enchantment = 1), cat))
        assertEquals(75, sellValue(ItemInstance(sword.id, enchantment = 1, affixes = listOf(keen.id)), cat))
        val sold = sell(run(inventory = Inventory(listOf(ItemInstance(sword.id, enchantment = 2)))), ItemInstance(sword.id, enchantment = 2), cat) as SellResult.Sold
        assertEquals(75, sold.amount)
    }
}
