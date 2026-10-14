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
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.OverworldMapId
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/59-action-upgrades.md's core resolution mechanism: materializing patches into a real Catalog, offering 3 random options, and applying the pick. */
class ActionUpgradesTest {

    private val archetype = Archetype(
        id = ArchetypeId("dummy"), name = "Dummy",
        abilities = AbilityScores(10, 10, 10, 10, 10, 10),
        baseMaxHp = 20, baseAc = 10, speedTiles = 4, baseMaxAp = 2, baseMaxMana = 0,
        actions = listOf(ActionId("strike")),
    )
    private val strike = ActionDef(
        ActionId("strike"), "Strike", Cost(ActionCost.Main, apCost = 1),
        Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single),
        listOf(EffectTemplate.DealDamage(Ref.EachTarget, 3, DamageType.Slashing)),
    )
    private val cat = Catalog(archetypes = mapOf(archetype.id to archetype), actions = mapOf(strike.id to strike))

    private fun member(id: String, patches: Map<ActionId, List<ActionPatch>> = emptyMap()) =
        PartyMember(MemberId(id), name = id, archetype = archetype.id, hp = 20, mana = 0, controller = Controller.Human, actionPatches = patches)

    private fun run(party: List<PartyMember>) = RunState(
        runId = RunId("run1"), seed = 1L, rng = RngState(seed = 1L), act = 1,
        overworldMap = OverworldMapId("m1"), partyPos = GridPos(0, 0), party = party,
    )

    @Test
    fun effectiveCatalogIsTheSameInstanceWhenNoPartyMemberHasAnyPatches() {
        val state = run(listOf(member("m1")))
        assertTrue(cat === state.effectiveCatalog(cat), "no patches anywhere — must not allocate a new Catalog")
    }

    @Test
    fun effectiveCatalogMaterializesAPatchedActionUnderADeterministicSyntheticId() {
        val state = run(listOf(member("m1", mapOf(ActionId("strike") to listOf(ActionPatch.IncreaseDamage(2))))))
        val effective = state.effectiveCatalog(cat)

        val syntheticId = upgradedActionId(MemberId("m1"), ActionId("strike"))
        val synthetic = effective.actionDef(syntheticId)
        assertEquals(5, (synthetic.effects.single() as EffectTemplate.DealDamage).amount)
        // The base action itself is untouched — other party members / other encounters still see it plain.
        assertEquals(3, (effective.actionDef(ActionId("strike")).effects.single() as EffectTemplate.DealDamage).amount)
    }

    @Test
    fun effectiveCatalogFoldsMultipleStackedPatchesInEarnedOrder() {
        val state = run(listOf(member("m1", mapOf(ActionId("strike") to listOf(ActionPatch.IncreaseDamage(2), ActionPatch.IncreaseDamage(1))))))
        val synthetic = state.effectiveCatalog(cat).actionDef(upgradedActionId(MemberId("m1"), ActionId("strike")))
        assertEquals(6, (synthetic.effects.single() as EffectTemplate.DealDamage).amount)
    }

    @Test
    fun candidateUpgradesFiltersOutGenericVerbsThatDoNotApply() {
        // strike is Melee/Single/1-AP — ReduceCost(1) would floor to 0 (never applies), IncreaseRange
        // needs a Tiles range (never applies), IncreaseTargets/WidenArea need a non-Single shape
        // (never apply) — only IncreaseDamage is legal, plus nothing authored.
        val options = candidateUpgrades(ActionId("strike"), cat)
        assertEquals(listOf("+2 Damage"), options.map { it.name })
    }

    private val jabs = ActionDef(
        ActionId("jabs"), "Jabs", Cost(ActionCost.Main, apCost = 1),
        Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single),
        listOf(EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 0, damage = de.jackbeback.pocketquest.core.model.DiceSpec(1, 4), damageType = DamageType.Piercing, hits = 2)),
    )
    private val catJabs = cat.copy(actions = cat.actions + (jabs.id to jabs))

    @Test
    fun candidateUpgradesOffersIncreaseHitsForARollAttackAction() {
        // jabs is Melee/Single/1-AP with a RollAttack — same legality shape as strike's own
        // IncreaseDamage-only case above, but this time IncreaseHits is the one that applies.
        val options = candidateUpgrades(ActionId("jabs"), catJabs)
        assertTrue(options.any { it.name == "+1 Hit" })
    }

    @Test
    fun candidateUpgradesIncludesAuthoredUpgradesForThisAction() {
        val authored = ActionUpgradeDef(ActionUpgradeId("u1"), ActionId("strike"), "Wicked Edge", "Bleeds on hit", patches = listOf(ActionPatch.IncreaseDamage(5)))
        val catWithUpgrade = cat.copy(actionUpgrades = mapOf(authored.id to authored))
        val options = candidateUpgrades(ActionId("strike"), catWithUpgrade)
        assertTrue(options.any { it.name == "Wicked Edge" && it.description == "Bleeds on hit" })
    }

    private val aoe = ActionDef(
        ActionId("aoe"), "Aoe", Cost(ActionCost.Main, apCost = 2),
        Targeting(TargetMode.Point, Range.Tiles(4), Shape.Sphere(1), maxTargets = 3),
        listOf(EffectTemplate.DealDamage(Ref.EachTarget, 2, DamageType.Fire)),
    )
    private val catAoe = cat.copy(actions = cat.actions + (aoe.id to aoe))

    @Test
    fun offerUpgradeOptionsNeverOffersTheSameOptionTwice() {
        // aoe is applicable to all 5 generic verbs — n=3 must still never repeat one.
        val (_, offered) = offerUpgradeOptions(aoe.id, catAoe, RngState(seed = 5L), n = 3)
        assertEquals(3, offered.size)
        assertEquals(offered.size, offered.distinct().size, "sampled without replacement — must never repeat")
    }

    @Test
    fun offerUpgradeOptionsCapsAtTheFullPoolWhenNExceedsIt() {
        val fullPool = candidateUpgrades(aoe.id, catAoe)
        val (_, offered) = offerUpgradeOptions(aoe.id, catAoe, RngState(seed = 5L), n = 10)
        assertEquals(fullPool.size, offered.size, "requesting more than the applicable pool must return the whole pool, not pad or crash")
    }

    @Test
    fun offerUpgradeOptionsAdvancesRngDeterministically() {
        val (rngA, offeredA) = offerUpgradeOptions(ActionId("strike"), cat, RngState(seed = 1L))
        val (rngB, offeredB) = offerUpgradeOptions(ActionId("strike"), cat, RngState(seed = 1L))
        assertEquals(rngA, rngB)
        assertEquals(offeredA, offeredB)
    }

    @Test
    fun applyUpgradeAppendsOntoWhateverThatActionAlreadyHasForThatMember() {
        val existing = mapOf(ActionId("strike") to listOf(ActionPatch.IncreaseDamage(1)))
        val state = run(listOf(member("m1", existing), member("m2")))
        val option = UpgradeOption("+2 Damage", "", listOf(ActionPatch.IncreaseDamage(2)))

        val updated = applyUpgrade(state, MemberId("m1"), ActionId("strike"), option)
        assertEquals(
            listOf(ActionPatch.IncreaseDamage(1), ActionPatch.IncreaseDamage(2)),
            updated.party.first { it.memberId == MemberId("m1") }.actionPatches.getValue(ActionId("strike")),
        )
        // The other member is untouched.
        assertEquals(emptyMap(), updated.party.first { it.memberId == MemberId("m2") }.actionPatches)
    }
}
