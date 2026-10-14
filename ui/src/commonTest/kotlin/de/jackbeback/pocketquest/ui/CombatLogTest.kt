package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.ActionCost
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.Actor
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Cost
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectCause
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameEvent
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.StackPolicy
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import de.jackbeback.pocketquest.core.model.TriggerId
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** docs/62-effect-cause-trace.md: [formatEvent]'s cause-suffix rendering, one case per [EffectCause] variant. */
class CombatLogTest {

    private val heroArchetype = Archetype(
        ArchetypeId("hero"), "Hero", AbilityScores(10, 10, 10, 10, 10, 10),
        baseMaxHp = 20, baseAc = 10, speedTiles = 6, baseMaxAp = 2, baseMaxMana = 0,
    )
    private val goblinArchetype = heroArchetype.copy(id = ArchetypeId("goblin"), name = "Goblin")

    private val catalog = Catalog(
        archetypes = mapOf(ArchetypeId("hero") to heroArchetype, ArchetypeId("goblin") to goblinArchetype),
        actions = mapOf(
            ActionId("quickJabs") to ActionDef(
                ActionId("quickJabs"), "Quick Jabs", Cost(ActionCost.Main),
                Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single), effects = emptyList(),
            ),
        ),
        statuses = mapOf(
            StatusId("bleeding") to StatusDef(StatusId("bleeding"), "Bleeding", StackPolicy.AddStacks),
        ),
        hazards = mapOf(
            de.jackbeback.pocketquest.core.model.HazardId("lava") to
                de.jackbeback.pocketquest.core.model.HazardDef(de.jackbeback.pocketquest.core.model.HazardId("lava"), "Lava"),
        ),
    )

    private fun entity(id: EntityId, archetype: ArchetypeId) =
        Entity(id, archetype, pos = GridPos(0, 0), health = null, resources = null, actor = Actor(Faction.Player, Controller.Human))

    private val hero = EntityId(0)
    private val goblin = EntityId(1)
    private val state = GameState(
        entities = listOf(entity(hero, ArchetypeId("hero")), entity(goblin, ArchetypeId("goblin"))),
        map = BattleMap(1, 1),
        turn = TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = TurnPhase.Main),
        rng = RngState(seed = 0L),
    )

    @Test
    fun fromActionCauseNamesTheActionAndTheCasterOnADamageTakenLine() {
        val cause = EffectCause.FromAction(ActionId("quickJabs"), hero)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 6, DamageType.Slashing, cause), state, catalog)
        assertEquals("Goblin takes 6 slashing damage (Quick Jabs, by Hero).", entry?.text)
    }

    @Test
    fun fromStatusCauseNamesTheStatusAndItsOriginalApplierWhenKnown() {
        val cause = EffectCause.FromStatus(StatusId("bleeding"), bearerId = goblin, sourceId = hero)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 2, DamageType.Piercing, cause), state, catalog)
        assertEquals("Goblin takes 2 piercing damage (Bleeding, applied by Hero).", entry?.text)
    }

    @Test
    fun fromStatusCauseOmitsTheAppliedBySuffixWhenNoSourceIsKnown() {
        val cause = EffectCause.FromStatus(StatusId("bleeding"), bearerId = goblin, sourceId = null)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 2, DamageType.Piercing, cause), state, catalog)
        assertEquals("Goblin takes 2 piercing damage (Bleeding).", entry?.text)
    }

    @Test
    fun fromStatusCauseOmitsTheAppliedBySuffixWhenTheSourceIsTheBearerItself() {
        // A status ticking on its own bearer with no distinct external applier (sourceId falls back
        // to the bearer, see statusTickEffects' own default) reads as plain "(Bleeding)", not the
        // slightly absurd "applied by Goblin" — same identity check Healed's old phrasing used.
        val cause = EffectCause.FromStatus(StatusId("bleeding"), bearerId = goblin, sourceId = goblin)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 2, DamageType.Piercing, cause), state, catalog)
        assertEquals("Goblin takes 2 piercing damage (Bleeding).", entry?.text)
    }

    @Test
    fun fromMapTriggerCauseReadsAsAPlainMapTriggerLabel() {
        val cause = EffectCause.FromMapTrigger(TriggerId("t1"))
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 3, DamageType.Fire, cause), state, catalog)
        assertEquals("Goblin takes 3 fire damage (map trigger).", entry?.text)
    }

    @Test
    fun unknownCauseLeavesTheLineExactlyAsItReadBeforeThisDoc() {
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 4, DamageType.Bludgeoning), state, catalog)
        assertEquals("Goblin takes 4 bludgeoning damage.", entry?.text)
    }

    @Test
    fun healedPrefersCauseOverTheOlderPlainSourceNamePhrasing() {
        val cause = EffectCause.FromAction(ActionId("quickJabs"), hero)
        val entry = formatEvent(GameEvent.Healed(goblin, 4, source = hero, cause = cause), state, catalog)
        assertEquals("Goblin heals 4 HP (Quick Jabs, by Hero).", entry?.text)
    }

    @Test
    fun fromHazardCauseNamesTheHazardAndItsIgnitingCasterWhenKnown() {
        val cause = EffectCause.FromHazard(de.jackbeback.pocketquest.core.model.HazardId("lava"), bearerId = goblin, sourceId = hero)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 3, DamageType.Fire, cause), state, catalog)
        assertEquals("Goblin takes 3 fire damage (Lava, by Hero).", entry?.text)
    }

    @Test
    fun fromHazardCauseOmitsTheBySuffixForAStaticUnsourcedHazard() {
        val cause = EffectCause.FromHazard(de.jackbeback.pocketquest.core.model.HazardId("lava"), bearerId = goblin, sourceId = null)
        val entry = formatEvent(GameEvent.DamageTaken(goblin, 3, DamageType.Fire, cause), state, catalog)
        assertEquals("Goblin takes 3 fire damage (Lava).", entry?.text)
    }

    @Test
    fun hazardSetEventNamesTheHazardWhenIgnitingATile() {
        val entry = formatEvent(GameEvent.HazardSet(GridPos(4, 2), de.jackbeback.pocketquest.core.model.HazardId("lava")), state, catalog)
        assertEquals("The ground at (4, 2) is set alight with Lava!", entry?.text)
    }

    @Test
    fun hazardSetEventWithNullHazardReadsAsClearedInstead() {
        val entry = formatEvent(GameEvent.HazardSet(GridPos(4, 2), null), state, catalog)
        assertEquals("The hazard at (4, 2) fades away.", entry?.text)
    }

    @Test
    fun hazardExpiredEventNamesTheHazardThatBurnedOut() {
        val entry = formatEvent(GameEvent.HazardExpired(GridPos(4, 2), de.jackbeback.pocketquest.core.model.HazardId("lava")), state, catalog)
        assertEquals("Lava burns out at (4, 2).", entry?.text)
    }

    @Test
    fun statusAppliedShowsItsCauseTheSameWayDamageTakenDoes() {
        val cause = EffectCause.FromAction(ActionId("quickJabs"), hero)
        val entry = formatEvent(GameEvent.StatusApplied(goblin, StatusId("bleeding"), 4, de.jackbeback.pocketquest.core.model.Expiry.Permanent, cause), state, catalog)
        assertNotNull(entry)
        assertEquals("Goblin gains Bleeding ×4 (Quick Jabs, by Hero).", entry.text)
    }
}
