package de.jackbeback.pocketquest.core.ai

import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ActiveStatus
import de.jackbeback.pocketquest.core.model.Actor
import de.jackbeback.pocketquest.core.model.ActionCost
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.AiActionCategory
import de.jackbeback.pocketquest.core.model.AiCondition
import de.jackbeback.pocketquest.core.model.AiGoal
import de.jackbeback.pocketquest.core.model.AiProfileDef
import de.jackbeback.pocketquest.core.model.AiProfileId
import de.jackbeback.pocketquest.core.model.AiTargetPreference
import de.jackbeback.pocketquest.core.model.AiTargetRelation
import de.jackbeback.pocketquest.core.model.AiTier
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.chebyshevDistanceTo
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Cost
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.DiceSpec
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.Flag
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Health
import de.jackbeback.pocketquest.core.model.LinkId
import de.jackbeback.pocketquest.core.model.Modifier
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.Resources
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.Side
import de.jackbeback.pocketquest.core.model.StackPolicy
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TargetFilter
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import de.jackbeback.pocketquest.core.model.WallEdge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val heroId = EntityId(0)
private val enemyAId = EntityId(1)
private val enemyBId = EntityId(2)

// docs/55-movement-resource-refactor.md: movement defaults to 6, matching this file's own
// archetype(...) helper's hardcoded `speedTiles = 6` — every Approach/Retreat/Wander test here
// relies on a nonzero movement budget, same as they always relied on nonzero ap before the split.
private fun entity(id: EntityId, pos: GridPos, hp: Int, faction: Faction, archetype: String, mana: Int = 0, movement: Int = 6) = Entity(
    id = id, archetype = ArchetypeId(archetype), pos = pos,
    health = Health(hp), resources = Resources(ap = 2, mana = mana, movement = movement),
    actor = Actor(faction, if (faction == Faction.Player) Controller.Human else Controller.Ai(de.jackbeback.pocketquest.core.model.AiProfileId("default"))),
)

private fun state(vararg entities: Entity) = GameState(
    entities = entities.toList(),
    map = BattleMap(10, 10),
    turn = TurnState(round = 1, order = entities.map { it.id }, activeIndex = 0, phase = TurnPhase.Main),
    rng = RngState(seed = 1, calls = 0),
)

private val meleeAutoHit = Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single, TargetFilter(faction = Faction.Enemy))
private val meleeHitsPlayers = Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single, TargetFilter(faction = Faction.Player))

private val tauntedDef = StatusDef(StatusId("taunted"), "Taunted", StackPolicy.Independent, modifiers = listOf(Modifier.Grant(Flag.Taunted)))

/** [Entity.copy] on the shared `entity()` helper — a taunted-by-[source] status, no expiry (permanent for the test's purposes). */
private fun Entity.taunted(source: EntityId) = copy(
    statuses = statuses + ActiveStatus(def = tauntedDef.id, sourceId = source, linkId = null, expiry = Expiry.Permanent, appliedAtVersion = 0),
)

/** attackBonus=10 against Expected's fixed d20=10.5 always beats any reasonable AC; 1d1 dice always roll exactly 1 — deterministic in both Live and Expected mode. */
private fun strikeAction(id: String, bonus: Int = 10, flatDamage: Int = 5, targeting: Targeting = meleeAutoHit) = ActionDef(
    id = ActionId(id), name = id,
    cost = Cost(action = ActionCost.Main),
    targeting = targeting,
    effects = listOf(
        EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, attackBonus = bonus, damage = DiceSpec(1, 1, flatDamage), damageType = DamageType.Slashing),
    ),
)

/** Basic Arrow's own real shape — "roll a save, deal damage on fail" — the exact pattern `categoryOf`'s flattenSaveBranches fix targets: [DealDamage] lives inside [EffectTemplate.RollSave.onFail], never at the action's own top level. Dc=1 so `Expected` mode always fails the save (any real ability score beats a Dc of 1 on the SUCCESS side... deliberately impossible-to-beat-low DC guarantees onFail fires, matching `strikeAction`'s own "deterministic in both Live and Expected mode" reasoning). */
private fun saveThenDamageAction(id: String, targeting: Targeting = meleeHitsPlayers) = ActionDef(
    id = ActionId(id), name = id,
    cost = Cost(action = ActionCost.Main),
    targeting = targeting,
    effects = listOf(
        EffectTemplate.RollSave(
            Ref.EachTarget, ability = Ability.Dex, dc = 30,
            onFail = listOf(EffectTemplate.DealDamage(Ref.EachTarget, amount = 3, damageType = DamageType.Piercing)),
        ),
    ),
)

private fun baseCatalog(vararg actions: ActionDef, archetypes: Map<ArchetypeId, Archetype> = emptyMap()) = Catalog(
    archetypes = archetypes,
    actions = actions.associateBy { it.id },
)

private fun archetype(id: String, actions: List<String>) = Archetype(
    id = ArchetypeId(id), name = id,
    abilities = AbilityScores(10, 10, 10, 10, 10, 10),
    baseMaxHp = 10, baseAc = 12, speedTiles = 6, baseMaxAp = 2, baseMaxMana = 10,
    actions = actions.map { ActionId(it) },
)

class ChooseActionTest {

    @Test
    fun picksTheOnlyLegalActionAndTarget() {
        val cat = baseCatalog(strikeAction("strike"), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "hero"),
        )
        val decision = chooseAction(s, heroId, cat)
        assertEquals(ActionId("strike"), decision?.actionId)
        assertEquals(listOf(enemyAId), decision?.ctx?.targets)
    }

    @Test
    fun returnsNullWhenArchetypeHasNoActions() {
        val cat = baseCatalog(archetypes = mapOf(ArchetypeId("passive") to archetype("passive", emptyList())))
        val s = state(entity(heroId, GridPos(0, 0), 20, Faction.Player, "passive"))
        assertNull(chooseAction(s, heroId, cat))
    }

    @Test
    fun returnsNullWhenTheOnlyTargetIsOutOfRange() {
        val cat = baseCatalog(strikeAction("strike"), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
            entity(enemyAId, GridPos(9, 9), 10, Faction.Enemy, "hero"), // far outside melee range
        )
        assertNull(chooseAction(s, heroId, cat))
    }

    @Test
    fun prefersAGuaranteedHitTargetOverAGuaranteedMiss() {
        val cat = baseCatalog(
            strikeAction("strike"),
            archetypes = mapOf(
                ArchetypeId("hero") to archetype("hero", listOf("strike")),
                ArchetypeId("squishy") to archetype("squishy", emptyList()).copy(baseAc = 1),
                ArchetypeId("armored") to archetype("armored", emptyList()).copy(baseAc = 40),
            ),
        )
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "armored"), // Expected 10.5+10 < 40 -> miss
            entity(enemyBId, GridPos(0, 1), 10, Faction.Enemy, "squishy"), // Expected 10.5+10 > 1 -> hit
        )
        val decision = chooseAction(s, heroId, cat)
        assertEquals(listOf(enemyBId), decision?.ctx?.targets, "should target the enemy it can actually hit, not the one it can't")
        assertTrue((decision?.score ?: 0) > 0)
    }

    @Test
    fun prefersTheHigherScoringOfTwoAvailableActions() {
        val cat = baseCatalog(
            strikeAction("weakStrike", flatDamage = 2),
            strikeAction("strongStrike", flatDamage = 11),
            archetypes = mapOf(ArchetypeId("duelist") to archetype("duelist", listOf("weakStrike", "strongStrike"))),
        )
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "duelist"),
            entity(enemyAId, GridPos(1, 0), 20, Faction.Enemy, "duelist"),
        )
        val decision = chooseAction(s, heroId, cat)
        assertEquals(ActionId("strongStrike"), decision?.actionId)
    }

    @Test
    fun buildsASelfOnlyContextWhenThatIsTheOnlyOption() {
        val brace = ActionDef(
            id = ActionId("brace"), name = "brace",
            cost = Cost(action = ActionCost.Main),
            targeting = Targeting(TargetMode.SelfOnly, Range.SelfRange, Shape.Single),
            effects = listOf(EffectTemplate.ApplyStatus(Ref.Caster, StatusId("braced"), expiry = Expiry.Permanent)),
        )
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brave") to archetype("brave", listOf("brace"))),
            actions = mapOf(brace.id to brace),
            statuses = mapOf(StatusId("braced") to StatusDef(StatusId("braced"), "Braced", StackPolicy.Independent)),
        )
        val s = state(entity(heroId, GridPos(0, 0), 20, Faction.Player, "brave"))
        val decision = chooseAction(s, heroId, cat)
        assertEquals(ActionId("brace"), decision?.actionId)
        assertEquals(listOf(heroId), decision?.ctx?.targets)
        assertEquals(GridPos(0, 0), decision?.ctx?.point)
    }

    @Test
    fun tauntOverridesTheNormalScoringAndForcesTheTaunterAsTarget() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("goblin") to archetype("goblin", listOf("strike"))),
            actions = mapOf(ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            statuses = mapOf(tauntedDef.id to tauntedDef),
        )
        val goblin = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "goblin")
        val tank = entity(heroId, GridPos(1, 0), 20, Faction.Player, "goblin") // survives the hit — no Died bonus
        val squishy = entity(enemyAId, GridPos(0, 1), 3, Faction.Player, "goblin") // 3 HP: the strike kills it, +1000 score

        // Baseline, no taunt: the AI goes for the kill, not the tank.
        val untaunted = chooseAction(state(goblin, tank, squishy), goblin.id, cat)
        assertEquals(listOf(squishy.id), untaunted?.ctx?.targets, "without taunt the AI should prefer the kill over the tankier target")

        // Same board, goblin now Taunted by the tank — must attack the tank instead, despite it scoring worse.
        val taunted = chooseAction(state(goblin.taunted(tank.id), tank, squishy), goblin.id, cat)
        assertEquals(listOf(tank.id), taunted?.ctx?.targets, "taunt must override the scoring heuristic entirely")
    }

    @Test
    fun tauntDoesNotForceAnUnreachableTaunterAndFallsBackToNormalTargeting() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("goblin") to archetype("goblin", listOf("strike"))),
            actions = mapOf(ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            statuses = mapOf(tauntedDef.id to tauntedDef),
        )
        val goblin = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "goblin").taunted(heroId)
        val tank = entity(heroId, GridPos(9, 9), 20, Faction.Player, "goblin") // the taunter, but out of melee range
        val squishy = entity(enemyAId, GridPos(0, 1), 10, Faction.Player, "goblin") // in range — the only reachable option

        val decision = chooseAction(state(goblin, tank, squishy), goblin.id, cat)
        assertEquals(listOf(squishy.id), decision?.ctx?.targets, "the taunter is unreachable for this action, so taunt must not force an impossible target")
    }

    @Test
    fun neverAttacksAnAllyEvenWhenItIsTheOnlyLegalTarget() {
        // TargetFilter left at "Any" (faction = null, the model default) — a real content gap found
        // live: an enemy with no true enemy in range but an ally in range would otherwise pick this
        // as its "least bad" legal option since defaultScoredChoice had no floor against negative
        // scores. Passing the turn must beat hurting your own side.
        val cat = baseCatalog(strikeAction("strike", targeting = meleeAutoHit.copy(filter = TargetFilter())), archetypes = mapOf(ArchetypeId("goblin") to archetype("goblin", listOf("strike"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Enemy, "goblin"),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "goblin"),
        )
        assertNull(chooseAction(s, heroId, cat))
    }

    @Test
    fun returnsNullWhenTheOnlyActionCostsMoreManaThanAvailable() {
        val pricey = strikeAction("pricey").let { it.copy(cost = it.cost.copy(mana = 5)) }
        val cat = baseCatalog(pricey, archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("pricey"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero", mana = 0),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "hero"),
        )
        assertNull(chooseAction(s, heroId, cat))
    }

    // --- docs/21-ai-behavior-spec.md: tiered profiles ---

    private fun healAction(id: String = "heal", amount: Int = 8) = ActionDef(
        id = ActionId(id), name = id,
        cost = Cost(action = ActionCost.Main),
        targeting = Targeting(TargetMode.SingleEntity, Range.Tiles(4), Shape.Single, TargetFilter(faction = Faction.Enemy), requiresLoS = false),
        effects = listOf(EffectTemplate.Heal(Ref.EachTarget, amount)),
    )

    private fun moveAction() = ActionDef(
        id = ActionId("move"), name = "move",
        cost = Cost(action = ActionCost.Movement(6)),
        targeting = Targeting(TargetMode.Path, Range.Tiles(8), Shape.Single, requiresLoS = false),
        effects = emptyList(),
    )

    @Test
    fun aHigherTierHealsAHurtAllyInsteadOfAttacking() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("medic") to archetype("medic", listOf("heal", "strike"))
                    .copy(aiProfile = AiProfileId("medic")),
            ),
            actions = mapOf(ActionId("heal") to healAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("medic") to AiProfileDef(
                    AiProfileId("medic"), "Medic",
                    tiers = listOf(AiTier(AiCondition.AnyAllyHpBelow(50), AiGoal.UseAction(AiActionCategory.Heal, AiTargetPreference.LowestHpPercent))),
                ),
            ),
        )
        val medic = entity(EntityId(3), GridPos(2, 2), 10, Faction.Enemy, "medic")
        val hurtAlly = entity(EntityId(4), GridPos(3, 2), 3, Faction.Enemy, "medic") // 30% HP — below the 50% threshold
        val player = entity(heroId, GridPos(2, 3), 10, Faction.Player, "medic")

        val decision = chooseAction(state(medic, hurtAlly, player), medic.id, cat)
        assertEquals(ActionId("heal"), decision?.actionId, "the hurt-ally tier must win over the default attack-scoring fallback")
        assertEquals(listOf(hurtAlly.id), decision?.ctx?.targets)
    }

    @Test
    fun aTierThatCantResolveFallsThroughToTheNextTierNotToNothing() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("fighter") to archetype("fighter", listOf("strike")) // no heal action known — tier 1's goal can never resolve
                    .copy(aiProfile = AiProfileId("brawler")),
            ),
            actions = mapOf(ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("brawler") to AiProfileDef(
                    AiProfileId("brawler"), "Brawler",
                    tiers = listOf(
                        AiTier(AiCondition.Always, AiGoal.UseAction(AiActionCategory.Heal, AiTargetPreference.LowestHpPercent)),
                        AiTier(AiCondition.Always, AiGoal.UseAction(AiActionCategory.Damage, AiTargetPreference.LowestHpPercent)),
                    ),
                ),
            ),
        )
        val brawler = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "fighter")
        val player = entity(heroId, GridPos(1, 0), 10, Faction.Player, "fighter")

        val decision = chooseAction(state(brawler, player), brawler.id, cat)
        assertEquals(ActionId("strike"), decision?.actionId, "tier 1 (Heal) matched Always but had no legal heal action — must fall through to tier 2, not return null")
    }

    @Test
    fun notInvertsTheWrappedConditionSoATierFiresOnlyWhenItDoesNotHold() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("brute") to archetype("brute", listOf("move", "strike"))
                    .copy(aiProfile = AiProfileId("freeRoamer")),
            ),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            statuses = mapOf(tauntedDef.id to tauntedDef),
            aiProfiles = mapOf(
                AiProfileId("freeRoamer") to AiProfileDef(
                    AiProfileId("freeRoamer"), "FreeRoamer",
                    tiers = listOf(AiTier(AiCondition.Not(AiCondition.IsTaunted), AiGoal.Approach)),
                ),
            ),
        )
        val brute = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute")
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute") // far outside melee range

        // Not taunted: Not(IsTaunted) holds -> Approach fires -> moves toward the player.
        val free = chooseAction(state(brute, player), brute.id, cat)
        assertEquals(ActionId("move"), free?.actionId, "Not(IsTaunted) must hold (and fire Approach) when the entity isn't taunted")

        // Taunted: Not(IsTaunted) no longer holds -> the tier's condition fails -> falls off the end
        // (no other tiers) into the default scorer, which finds nothing legal (out of melee range).
        val bound = chooseAction(state(brute.taunted(heroId), player), brute.id, cat)
        assertNull(bound, "Not(IsTaunted) must NOT hold once taunted, so the Approach tier must not fire")
    }

    @Test
    fun targetRelationEnemyOnlyNeverPicksAnAllyEvenWhenPreferenceFavorsIt() {
        // The action's own filter is deliberately permissive (Any) — proves the AI-side
        // targetRelation is doing the excluding here, not the action's own TargetFilter.
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("goblin") to archetype("goblin", listOf("strike")).copy(aiProfile = AiProfileId("disciplined")),
            ),
            actions = mapOf(ActionId("strike") to strikeAction("strike", targeting = meleeAutoHit.copy(filter = TargetFilter()))),
            aiProfiles = mapOf(
                AiProfileId("disciplined") to AiProfileDef(
                    AiProfileId("disciplined"), "Disciplined",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.UseAction(AiActionCategory.Damage, AiTargetPreference.LowestHpPercent, AiTargetRelation.EnemyOnly))),
                ),
            ),
        )
        val goblin = entity(EntityId(3), GridPos(1, 1), 10, Faction.Enemy, "goblin")
        val hurtAlly = entity(enemyAId, GridPos(1, 0), 1, Faction.Enemy, "goblin") // lowest HP — would win LowestHpPercent unfiltered
        val player = entity(heroId, GridPos(0, 1), 15, Faction.Player, "goblin")

        val decision = chooseAction(state(goblin, hurtAlly, player), goblin.id, cat)
        assertEquals(listOf(player.id), decision?.ctx?.targets, "EnemyOnly must exclude the ally target even though it has lower HP")
    }

    /**
     * Real bug found live: an archer with `category: Damage` pinned to its own arrow — authored
     * exactly like Basic Arrow, "roll a save, deal damage on fail" — never fired it, silently
     * falling through to a lower "retreat" tier instead, every single turn, even standing right next
     * to its target. `categoryOf` only ever scanned the action's TOP-LEVEL effects list, and a save's
     * `DealDamage` lives nested inside `RollSave.onFail`, invisible to that scan.
     */
    @Test
    fun useActionCategoryDamageMatchesASaveThenDamageActionNotJustARollAttack() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("archer") to archetype("archer", listOf("arrow")).copy(aiProfile = AiProfileId("shooter")),
            ),
            actions = mapOf(ActionId("arrow") to saveThenDamageAction("arrow")),
            aiProfiles = mapOf(
                AiProfileId("shooter") to AiProfileDef(
                    AiProfileId("shooter"), "Shooter",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.UseAction(AiActionCategory.Damage, AiTargetPreference.Nearest, AiTargetRelation.EnemyOnly))),
                ),
            ),
        )
        val archer = entity(EntityId(3), GridPos(1, 1), 10, Faction.Enemy, "archer")
        val player = entity(heroId, GridPos(2, 1), 10, Faction.Player, "archer")

        val decision = chooseAction(state(archer, player), archer.id, cat)
        assertEquals(ActionId("arrow"), decision?.actionId, "category: Damage must match a save-then-damage action, not just a direct RollAttack")
    }

    @Test
    fun targetRelationAllyOnlyNeverPicksAnEnemy() {
        val permissiveHeal = healAction().let { it.copy(targeting = it.targeting.copy(filter = TargetFilter())) }
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("medic") to archetype("medic", listOf("heal")).copy(aiProfile = AiProfileId("carefulMedic")),
            ),
            actions = mapOf(ActionId("heal") to permissiveHeal),
            aiProfiles = mapOf(
                AiProfileId("carefulMedic") to AiProfileDef(
                    AiProfileId("carefulMedic"), "CarefulMedic",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.UseAction(AiActionCategory.Heal, AiTargetPreference.LowestHpPercent, AiTargetRelation.AllyOnly))),
                ),
            ),
        )
        val medic = entity(EntityId(3), GridPos(2, 2), 10, Faction.Enemy, "medic")
        val hurtOpponent = entity(heroId, GridPos(2, 3), 1, Faction.Player, "medic") // lowest HP but the wrong side
        val ally = entity(enemyAId, GridPos(3, 2), 8, Faction.Enemy, "medic")

        val decision = chooseAction(state(medic, hurtOpponent, ally), medic.id, cat)
        assertEquals(listOf(ally.id), decision?.ctx?.targets, "AllyOnly must exclude the Player-faction target even though it has lower HP")
    }

    @Test
    fun directionModeActionCanNowBeSelectedByTheDefaultScorer() {
        // Regression for a real live bug: candidateContexts() used to return emptyList() for
        // TargetMode.Direction unconditionally, so a Direction-targeted action (an archer's arrow
        // shot, aimed via "at" rather than picked from a legal-target list) could NEVER be chosen by
        // any AI code path, no matter the profile/tiers/range. This proves the fix: aiming at the
        // player's own tile now becomes a real candidate.
        val arrow = strikeAction("arrow", targeting = Targeting(TargetMode.Direction, Range.Tiles(6), Shape.Single, TargetFilter(faction = Faction.Player)))
        val cat = baseCatalog(arrow, archetypes = mapOf(ArchetypeId("archer") to archetype("archer", listOf("arrow"))))
        val s = state(
            entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "archer"),
            entity(heroId, GridPos(4, 0), 10, Faction.Player, "archer"), // 4 tiles away, within range 6
        )
        val decision = chooseAction(s, EntityId(3), cat)
        assertEquals(ActionId("arrow"), decision?.actionId)
        assertEquals(listOf(heroId), decision?.ctx?.targets)
    }

    @Test
    fun directionModeActionIsNotOfferedWhenNothingIsInRange() {
        val arrow = strikeAction("arrow", targeting = Targeting(TargetMode.Direction, Range.Tiles(6), Shape.Single, TargetFilter(faction = Faction.Player)))
        val cat = baseCatalog(arrow, archetypes = mapOf(ArchetypeId("archer") to archetype("archer", listOf("arrow"))))
        val s = state(
            entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "archer"),
            entity(heroId, GridPos(9, 9), 10, Faction.Player, "archer"), // far outside range 6
        )
        assertNull(chooseAction(s, EntityId(3), cat))
    }

    @Test
    fun aTieredProfileCanUseADirectionModeActionByPinnedActionIdWhenAPlayerIsInRange() {
        // Reproduces the actual reported scenario end to end: a tiered profile (mirroring profile2's
        // real shape) pinned to a specific Direction-mode ranged action, gated by CanUseAction on
        // that same action — must fire once a player comes within its range.
        val arrow = strikeAction("arrow", targeting = Targeting(TargetMode.Direction, Range.Tiles(6), Shape.Single, TargetFilter(faction = Faction.Player)))
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("archer") to archetype("archer", listOf("arrow")).copy(aiProfile = AiProfileId("marksman2"))),
            actions = mapOf(ActionId("arrow") to arrow),
            aiProfiles = mapOf(
                AiProfileId("marksman2") to AiProfileDef(
                    AiProfileId("marksman2"), "Marksman2",
                    tiers = listOf(AiTier(AiCondition.CanUseAction(actionId = ActionId("arrow")), AiGoal.UseAction(actionId = ActionId("arrow"), targetPreference = AiTargetPreference.Nearest, targetRelation = AiTargetRelation.EnemyOnly))),
                ),
            ),
        )
        val archer = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "archer")
        val player = entity(heroId, GridPos(4, 0), 10, Faction.Player, "archer")

        val outOfRange = chooseAction(state(archer, player.copy(pos = GridPos(9, 9))), archer.id, cat)
        assertNull(outOfRange, "player out of range — tier must not fire")

        val inRange = chooseAction(state(archer, player), archer.id, cat)
        assertEquals(ActionId("arrow"), inRange?.actionId, "player within the arrow's range — tier must fire")
        assertEquals(listOf(heroId), inRange?.ctx?.targets)
    }

    @Test
    fun canUseActionRespectsRealRangeAndLineOfSightNotJustChebyshevDistance() {
        // A wall sits directly between caster and target — well within the numeric range (4 of 5
        // tiles), but LoS-blocked. The OLD EnemyCountInRange (pure Chebyshev distance, no LoS) would
        // have called this "in range." CanUseAction must not, since it delegates to the exact same
        // canPerform/legalTargets pipeline perform() itself uses (targeting.requiresLoS defaults true).
        val rangedShot = strikeAction("shot", targeting = meleeHitsPlayers.copy(range = Range.Tiles(5)))
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("archer") to archetype("archer", listOf("shot")).copy(aiProfile = AiProfileId("marksman"))),
            actions = mapOf(ActionId("shot") to rangedShot),
            aiProfiles = mapOf(
                AiProfileId("marksman") to AiProfileDef(
                    AiProfileId("marksman"), "Marksman",
                    tiers = listOf(AiTier(AiCondition.CanUseAction(actionId = ActionId("shot")), AiGoal.UseAction(actionId = ActionId("shot"), targetPreference = AiTargetPreference.Nearest))),
                ),
            ),
        )
        val wallEdges = setOf(WallEdge(GridPos(2, 0), Side.East))
        val blockedMap = BattleMap(10, 10, wallEdges = wallEdges)
        val openMap = BattleMap(10, 10)
        val archer = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "archer")
        val player = entity(heroId, GridPos(4, 0), 10, Faction.Player, "archer") // 4 tiles away — within range 5

        fun stateWith(map: BattleMap) = GameState(
            entities = listOf(archer, player), map = map,
            turn = TurnState(round = 1, order = listOf(archer.id, player.id), activeIndex = 0, phase = TurnPhase.Main),
            rng = RngState(seed = 1, calls = 0),
        )

        assertNull(chooseAction(stateWith(blockedMap), archer.id, cat), "in numeric range but LoS-blocked — CanUseAction must not hold")
        assertEquals(ActionId("shot"), chooseAction(stateWith(openMap), archer.id, cat)?.actionId, "same distance, no wall — CanUseAction must hold")
    }

    @Test
    fun useActionActionIdPinsToASpecificActionExcludingWhatOtherActionsCouldReach() {
        // meleeStrike can only reach the adjacent target; rangedShot can reach both. Farthest
        // preference alone would pick the far target via rangedShot — pinning actionId to
        // meleeStrike must exclude that option entirely, not just prefer it.
        val meleeStrike = strikeAction("meleeStrike", targeting = meleeHitsPlayers)
        val rangedShot = strikeAction("rangedShot", targeting = meleeHitsPlayers.copy(range = Range.Tiles(5)))
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("fighter") to archetype("fighter", listOf("meleeStrike", "rangedShot")).copy(aiProfile = AiProfileId("disciplined2"))),
            actions = mapOf(ActionId("meleeStrike") to meleeStrike, ActionId("rangedShot") to rangedShot),
            aiProfiles = mapOf(
                AiProfileId("disciplined2") to AiProfileDef(
                    AiProfileId("disciplined2"), "Disciplined2",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.UseAction(actionId = ActionId("meleeStrike"), targetPreference = AiTargetPreference.Farthest))),
                ),
            ),
        )
        val fighter = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "fighter")
        val nearPlayer = entity(heroId, GridPos(1, 0), 10, Faction.Player, "fighter") // adjacent — reachable by both actions
        val farPlayer = entity(enemyAId, GridPos(4, 0), 10, Faction.Player, "fighter") // only rangedShot can reach this one

        val decision = chooseAction(state(fighter, nearPlayer, farPlayer), fighter.id, cat)
        assertEquals(ActionId("meleeStrike"), decision?.actionId)
        assertEquals(listOf(nearPlayer.id), decision?.ctx?.targets, "pinned to meleeStrike, the far target (only reachable via rangedShot) must be excluded even though Farthest would otherwise prefer it")
    }

    @Test
    fun selfManaBelowGatesOnPercentOfMaxNotRawAmount() {
        // archetype()'s baseMaxMana is 10, so mana=2 is 20% (below 30%), mana=5 is 50% (not below 30%).
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brute") to archetype("brute", listOf("move", "strike")).copy(aiProfile = AiProfileId("conserver"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("conserver") to AiProfileDef(AiProfileId("conserver"), "Conserver", tiers = listOf(AiTier(AiCondition.SelfManaBelow(30), AiGoal.Approach))),
            ),
        )
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute") // far outside melee range either way

        val lowMana = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute", mana = 2)
        assertEquals(ActionId("move"), chooseAction(state(lowMana, player), lowMana.id, cat)?.actionId, "20% mana must be below the 30% threshold")

        val healthyMana = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute", mana = 5)
        assertNull(chooseAction(state(healthyMana, player), healthyMana.id, cat), "50% mana must NOT be below the 30% threshold, and nothing else is legal at this range")
    }

    @Test
    fun selfManaAtLeastGatesOnRawAmountNotPercent() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brute") to archetype("brute", listOf("move", "strike")).copy(aiProfile = AiProfileId("hoarder"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("hoarder") to AiProfileDef(AiProfileId("hoarder"), "Hoarder", tiers = listOf(AiTier(AiCondition.SelfManaAtLeast(5), AiGoal.Approach))),
            ),
        )
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute")

        val flush = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute", mana = 5)
        assertEquals(ActionId("move"), chooseAction(state(flush, player), flush.id, cat)?.actionId, "mana == 5 must satisfy atLeast(5)")

        val short = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute", mana = 4)
        assertNull(chooseAction(state(short, player), short.id, cat), "mana == 4 must NOT satisfy atLeast(5)")
    }

    @Test
    fun reactionAvailableGatesOnResourcesReactionUsed() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brute") to archetype("brute", listOf("move", "strike")).copy(aiProfile = AiProfileId("cautious2"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("cautious2") to AiProfileDef(AiProfileId("cautious2"), "Cautious2", tiers = listOf(AiTier(AiCondition.ReactionAvailable, AiGoal.Approach))),
            ),
        )
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute")
        val readyBrute = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute") // entity()'s Resources defaults reactionUsed = false
        assertEquals(ActionId("move"), chooseAction(state(readyBrute, player), readyBrute.id, cat)?.actionId)

        val spentBrute = readyBrute.copy(resources = readyBrute.resources!!.copy(reactionUsed = true))
        assertNull(chooseAction(state(spentBrute, player), spentBrute.id, cat))
    }

    @Test
    fun roundAtLeastGatesOnTheCurrentRound() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brute") to archetype("brute", listOf("move", "strike")).copy(aiProfile = AiProfileId("lateBloomer"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("lateBloomer") to AiProfileDef(AiProfileId("lateBloomer"), "LateBloomer", tiers = listOf(AiTier(AiCondition.RoundAtLeast(3), AiGoal.Approach))),
            ),
        )
        val brute = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute")
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute")

        val roundTwo = state(brute, player).copy(turn = TurnState(round = 2, order = listOf(brute.id, player.id), activeIndex = 0, phase = TurnPhase.Main))
        assertNull(chooseAction(roundTwo, brute.id, cat), "round 2 must not satisfy roundAtLeast(3)")

        val roundThree = roundTwo.copy(turn = roundTwo.turn.copy(round = 3))
        assertEquals(ActionId("move"), chooseAction(roundThree, brute.id, cat)?.actionId, "round 3 must satisfy roundAtLeast(3)")
    }

    @Test
    fun anyEnemyConcentratingReadsTheConcentratingField() {
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("brute") to archetype("brute", listOf("move", "strike")).copy(aiProfile = AiProfileId("breaker"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("breaker") to AiProfileDef(AiProfileId("breaker"), "Breaker", tiers = listOf(AiTier(AiCondition.AnyEnemyConcentrating, AiGoal.Approach))),
            ),
        )
        val brute = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute")
        val calmPlayer = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute")
        assertNull(chooseAction(state(brute, calmPlayer), brute.id, cat), "no enemy concentrating — tier must not fire")

        val concentratingPlayer = calmPlayer.copy(concentrating = LinkId(1))
        assertEquals(ActionId("move"), chooseAction(state(brute, concentratingPlayer), brute.id, cat)?.actionId, "an enemy concentrating must fire the tier")
    }

    @Test
    fun retreatMovesAwayFromTheNearestEnemyRatherThanScoringAnAttack() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("coward") to archetype("coward", listOf("move", "strike"))
                    .copy(aiProfile = AiProfileId("coward")),
            ),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("coward") to AiProfileDef(
                    AiProfileId("coward"), "Coward",
                    tiers = listOf(AiTier(AiCondition.SelfHpBelow(50), AiGoal.Retreat)),
                ),
            ),
        )
        val coward = entity(EntityId(3), GridPos(5, 5), 2, Faction.Enemy, "coward") // 20% HP — below the 50% threshold
        val player = entity(heroId, GridPos(4, 5), 10, Faction.Player, "coward") // adjacent — a free, guaranteed-hit strike is available

        val decision = chooseAction(state(coward, player), coward.id, cat)
        assertEquals(ActionId("move"), decision?.actionId, "low HP must trigger Retreat instead of the available (and normally-preferred) attack")
        val destination = decision?.ctx?.point
        requireNotNull(destination)
        assertTrue(destination.chebyshevDistanceTo(player.pos!!) > GridPos(5, 5).chebyshevDistanceTo(player.pos!!), "must move farther from the threat, not stay put or move closer")
    }

    @Test
    fun approachMovesTowardTheNearestEnemyWhenNothingIsInRange() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("brute") to archetype("brute", listOf("move", "strike"))
                    .copy(aiProfile = AiProfileId("hunter")),
            ),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("hunter") to AiProfileDef(
                    AiProfileId("hunter"), "Hunter",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.Approach)),
                ),
            ),
        )
        val brute = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "brute")
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "brute") // far outside melee range

        val decision = chooseAction(state(brute, player), brute.id, cat)
        assertEquals(ActionId("move"), decision?.actionId)
        val destination = decision?.ctx?.point
        requireNotNull(destination)
        assertTrue(destination.chebyshevDistanceTo(player.pos!!) < GridPos(0, 0).chebyshevDistanceTo(player.pos!!), "must move closer to the distant enemy, not stay put or move away")
    }

    /**
     * Real bug found live: an enemy already standing adjacent to its target kept choosing "move"
     * every turn instead of ever attacking — Approach's own `approachDestination` ranks candidate
     * "tiles adjacent to the target" by routing to each with `findPath`, and the mover's OWN current
     * tile is one of those candidates once it's already adjacent; `findPath` used to treat that
     * `from == to` query as blocked (occupied by the mover itself) and return null, so the "I'm
     * already there" candidate got silently dropped in favor of some OTHER, genuinely-different
     * adjacent tile — Approach never bailed out via its own `destination == pos` check, so tier 0
     * (`Always -> Approach`) kept winning and the attack tier below it was never reached. Root cause
     * fixed in `findPath` itself (`Pathfinding.kt`'s `fromEqualsToIsNeverBlockedByTheMoversOwnOccupiedTile`
     * pins that directly) — this test pins the AI-visible symptom end to end.
     */
    @Test
    fun approachFallsThroughToTheAttackTierWhenAlreadyAdjacent() {
        val cat = Catalog(
            archetypes = mapOf(
                ArchetypeId("brute") to archetype("brute", listOf("move", "strike"))
                    .copy(aiProfile = AiProfileId("hunter")),
            ),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("hunter") to AiProfileDef(
                    AiProfileId("hunter"), "Hunter",
                    tiers = listOf(
                        AiTier(AiCondition.Always, AiGoal.Approach),
                        AiTier(AiCondition.Always, AiGoal.UseAction(targetPreference = AiTargetPreference.Nearest, targetRelation = AiTargetRelation.EnemyOnly)),
                    ),
                ),
            ),
        )
        val brute = entity(EntityId(3), GridPos(1, 1), 10, Faction.Enemy, "brute")
        val player = entity(heroId, GridPos(2, 1), 10, Faction.Player, "brute") // already adjacent

        val decision = chooseAction(state(brute, player), brute.id, cat)
        assertEquals(ActionId("strike"), decision?.actionId, "already adjacent — Approach must yield to the attack tier below it, not re-pick a pointless move")
    }

    @Test
    fun approachRoutesAroundAWallInsteadOfOscillatingAgainstIt() {
        // A wall blocks crossing between col 4 and col 5 for rows 0..3 only (a gap lower down) —
        // found live: ranking reachableTiles by straight-line Chebyshev distance to the enemy picked
        // whichever reachable tile LOOKED closest even though the wall made it a dead end, so the AI
        // pinned itself against the wall and alternated one tile down / one tile up forever instead
        // of detouring through the gap.
        val wallEdges = (0..3).map { row -> WallEdge(GridPos(4, row), Side.East) }.toSet()
        val map = BattleMap(10, 10, wallEdges = wallEdges)
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("hunter") to archetype("hunter", listOf("move", "strike")).copy(aiProfile = AiProfileId("hunter"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("hunter") to AiProfileDef(AiProfileId("hunter"), "Hunter", tiers = listOf(AiTier(AiCondition.Always, AiGoal.Approach))),
            ),
        )
        val enemy = entity(heroId, GridPos(5, 0), 10, Faction.Player, "hunter")
        var hunter = entity(EntityId(3), GridPos(4, 0), 10, Faction.Enemy, "hunter") // already pinned against the wall, mirroring the reported live state

        fun stateWith(hunterPos: GridPos) = GameState(
            entities = listOf(hunter.copy(pos = hunterPos), enemy),
            map = map,
            turn = TurnState(round = 1, order = listOf(hunter.id, enemy.id), activeIndex = 0, phase = TurnPhase.Main),
            rng = RngState(seed = 1, calls = 0),
        )

        val first = chooseAction(stateWith(hunter.pos!!), hunter.id, cat)
        requireNotNull(first?.ctx?.point) { "must find a route through the gap, not give up" }
        assertTrue(first.ctx.point != GridPos(4, 0), "must not stand still at the wall-pinned tile")

        val second = chooseAction(stateWith(first.ctx.point!!), hunter.id, cat)
        requireNotNull(second?.ctx?.point)
        assertTrue(second.ctx.point != GridPos(4, 0), "must not backtrack to the original wall-pinned tile on the very next turn")
    }

    @Test
    fun wanderMovesSomewhereWhenApproachHasNoRouteAtAllToTheNearestEnemy() {
        // docs/48-gates-and-wander-ai.md: a full wall (no gap anywhere) between col 4 and col 5,
        // every row — Approach's own approachDestination finds no route to any tile adjacent to the
        // enemy at all, so its tier's goal resolves null and falls through to the trailing Wander
        // tier, matching the beast-behind-a-closed-gate scenario the doc specs.
        val wallEdges = (0..9).map { row -> WallEdge(GridPos(4, row), Side.East) }.toSet()
        val map = BattleMap(10, 10, wallEdges = wallEdges)
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("beast") to archetype("beast", listOf("move", "strike")).copy(aiProfile = AiProfileId("caged"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("caged") to AiProfileDef(
                    AiProfileId("caged"), "Caged",
                    tiers = listOf(AiTier(AiCondition.Always, AiGoal.Approach), AiTier(AiCondition.Always, AiGoal.Wander)),
                ),
            ),
        )
        val beast = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "beast")
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "beast") // unreachable, fully walled off
        val s = GameState(
            entities = listOf(beast, player),
            map = map,
            turn = TurnState(round = 1, order = listOf(beast.id, player.id), activeIndex = 0, phase = TurnPhase.Main),
            rng = RngState(seed = 1, calls = 0),
        )

        val decision = chooseAction(s, beast.id, cat)
        assertEquals(ActionId("move"), decision?.actionId, "Approach must fail (no route) and fall through to Wander, not pass the turn")
        val destination = decision?.ctx?.point
        requireNotNull(destination)
        assertTrue(destination != GridPos(0, 0), "must actually move, not stand still")
        assertTrue(destination.col <= 4, "must stay on its own side of the full wall — Wander only ever picks a reachable tile")
    }

    @Test
    fun wanderIsDeterministicForTheSameStateVersion() {
        val wallEdges = (0..9).map { row -> WallEdge(GridPos(4, row), Side.East) }.toSet()
        val map = BattleMap(10, 10, wallEdges = wallEdges)
        val cat = Catalog(
            archetypes = mapOf(ArchetypeId("beast") to archetype("beast", listOf("move", "strike")).copy(aiProfile = AiProfileId("caged"))),
            actions = mapOf(ActionId("move") to moveAction(), ActionId("strike") to strikeAction("strike", targeting = meleeHitsPlayers)),
            aiProfiles = mapOf(
                AiProfileId("caged") to AiProfileDef(AiProfileId("caged"), "Caged", tiers = listOf(AiTier(AiCondition.Always, AiGoal.Wander))),
            ),
        )
        val beast = entity(EntityId(3), GridPos(0, 0), 10, Faction.Enemy, "beast")
        val player = entity(heroId, GridPos(9, 9), 10, Faction.Player, "beast")
        val s = GameState(
            entities = listOf(beast, player),
            map = map,
            turn = TurnState(round = 1, order = listOf(beast.id, player.id), activeIndex = 0, phase = TurnPhase.Main),
            rng = RngState(seed = 1, calls = 0),
        )

        val first = chooseAction(s, beast.id, cat)
        val second = chooseAction(s, beast.id, cat)
        assertEquals(first?.ctx?.point, second?.ctx?.point, "same GameState.version + entityId must pick the exact same destination — no hidden mutable RNG involved")
    }

    @Test
    fun anArchetypeWithNoAuthoredProfileBehavesExactlyLikeTheOriginalScorer() {
        // "medic" archetype here never sets aiProfile — stays at the zero-config default, and
        // catalog.aiProfiles is empty entirely. Must fall straight to defaultScoredChoice, proving
        // this whole system is additive: existing content is unaffected until it opts in.
        val cat = baseCatalog(strikeAction("strike"), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "hero"),
        )
        val decision = chooseAction(s, heroId, cat)
        assertEquals(ActionId("strike"), decision?.actionId)
    }

    @Test
    fun anEnemyOnAnUnrevealedTileSkipsItsTurnEntirely() {
        // Adjacent (a legal melee target either way) so the only thing that can make this null is
        // the fog check itself, not an out-of-range target. meleeHitsPlayers, not meleeAutoHit — the
        // ENEMY is the caster here, so its filter must accept a Player-faction target.
        val cat = baseCatalog(strikeAction("strike", targeting = meleeHitsPlayers), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        val s = state(
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "hero"),
        ).copy(map = BattleMap(10, 10, fogOfWar = true))
        // No revealedTiles at all — the enemy's own tile was never revealed.
        assertNull(chooseAction(s, enemyAId, cat), "an enemy standing on a never-revealed tile must do nothing")
    }

    @Test
    fun anEnemyOnARevealedTileActsNormally() {
        val cat = baseCatalog(strikeAction("strike", targeting = meleeHitsPlayers), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        val enemyPos = GridPos(1, 0)
        // enemyA listed first — state()'s activeIndex=0 makes whichever entity comes first the
        // active turn-taker, and chooseAction is called for enemyAId here.
        val s = state(
            entity(enemyAId, enemyPos, 10, Faction.Enemy, "hero"),
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
        ).copy(map = BattleMap(10, 10, fogOfWar = true), revealedTiles = setOf(enemyPos))
        assertEquals(ActionId("strike"), chooseAction(s, enemyAId, cat)?.actionId)
    }

    @Test
    fun fogOfWarOffNeverSkipsAnyoneEvenWithNoRevealedTiles() {
        val cat = baseCatalog(strikeAction("strike", targeting = meleeHitsPlayers), archetypes = mapOf(ArchetypeId("hero") to archetype("hero", listOf("strike"))))
        // enemyA listed first — see note above, chooseAction is called for enemyAId.
        val s = state(
            entity(enemyAId, GridPos(1, 0), 10, Faction.Enemy, "hero"),
            entity(heroId, GridPos(0, 0), 20, Faction.Player, "hero"),
        ) // state()'s BattleMap(10, 10) already defaults fogOfWar off
        assertEquals(ActionId("strike"), chooseAction(s, enemyAId, cat)?.actionId)
    }
}
