package de.jackbeback.pocketquest.core.rules.action

import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.ActionCtx
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.ActiveStatus
import de.jackbeback.pocketquest.core.model.Actor
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.DiceSpec
import de.jackbeback.pocketquest.core.model.Effect
import de.jackbeback.pocketquest.core.model.EffectCause
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Health
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.Side
import de.jackbeback.pocketquest.core.model.SlotKey
import de.jackbeback.pocketquest.core.model.SlotValue
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TeleportDestination
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import de.jackbeback.pocketquest.core.model.WallEdge
import kotlin.test.Test
import kotlin.test.assertEquals

class InstantiateTest {

    private val caster = EntityId(1)
    private val cat = Catalog()

    /** No entity/state-derived data needed for most templates — a minimal empty board suffices. */
    private val state = GameState(entities = emptyList(), map = BattleMap(10, 10), turn = TurnState(round = 1, order = emptyList(), activeIndex = 0, phase = TurnPhase.Main), rng = RngState(seed = 1))

    private fun entity(id: EntityId, pos: GridPos) = Entity(
        id = id, archetype = ArchetypeId("dummy"), pos = pos,
        health = Health(10), resources = null, actor = Actor(Faction.Player, Controller.Human),
    )

    @Test
    fun casterRefResolvesToTheActingEntity() {
        val template = EffectTemplate.DealDamage(Ref.Caster, 5, DamageType.Fire)
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(listOf(Effect.DealDamage(caster, 5, DamageType.Fire)), template.instantiate(state, ctx, cat))
    }

    @Test
    fun eachTargetExpandsToOneEffectPerTargetSortedByEntityId() {
        val template = EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("burn"), stacks = 1, expiry = Expiry.Permanent)
        // Deliberately out-of-order targets list — instantiate must sort, not preserve list order.
        val ctx = ActionCtx(caster, targets = listOf(EntityId(30), EntityId(10), EntityId(20)))
        val result = template.instantiate(state, ctx, cat)

        assertEquals(
            listOf(
                Effect.ApplyStatus(EntityId(10), StatusId("burn"), 1, Expiry.Permanent),
                Effect.ApplyStatus(EntityId(20), StatusId("burn"), 1, Expiry.Permanent),
                Effect.ApplyStatus(EntityId(30), StatusId("burn"), 1, Expiry.Permanent),
            ),
            result,
        )
    }

    @Test
    fun slotRefResolvesToAnEntitySlotValue() {
        val key = SlotKey("markedTarget")
        val template = EffectTemplate.DealDamage(Ref.Slot(key), 3, DamageType.Poison)
        val ctx = ActionCtx(caster, targets = emptyList(), slots = mapOf(key to SlotValue.EntitySlot(EntityId(99))))
        assertEquals(listOf(Effect.DealDamage(EntityId(99), 3, DamageType.Poison)), template.instantiate(state, ctx, cat))
    }

    @Test
    fun slotRefWithNoMatchingSlotProducesNoEffects() {
        val template = EffectTemplate.DealDamage(Ref.Slot(SlotKey("missing")), 3, DamageType.Poison)
        val ctx = ActionCtx(caster, targets = emptyList())
        assertEquals(emptyList(), template.instantiate(state, ctx, cat))
    }

    @Test
    fun rollAttackResolvesBothAttackerAndTargetRefs() {
        val template = EffectTemplate.RollAttack(
            attacker = Ref.Caster,
            target = Ref.EachTarget,
            attackBonus = 4,
            damage = DiceSpec(1, 8, 0),
            damageType = DamageType.Slashing,
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(5)))
        assertEquals(
            listOf(Effect.RollAttack(caster, EntityId(5), 4, emptySet(), DiceSpec(1, 8, 0), DamageType.Slashing)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun rollSaveRecursivelyInstantiatesOnSuccessAndOnFailBranches() {
        // The 'half damage on a successful save' example from docs/05, expressed as two
        // fully-instantiated branches rather than a runtime slot lookup.
        val template = EffectTemplate.RollSave(
            target = Ref.EachTarget,
            ability = Ability.Dex,
            dc = 14,
            onSuccess = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 5, DamageType.Fire)),
            onFail = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 10, DamageType.Fire)),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(7)))
        val result = template.instantiate(state, ctx, cat)

        assertEquals(
            listOf(
                Effect.RollSave(
                    target = EntityId(7),
                    ability = Ability.Dex,
                    dc = 14,
                    source = caster,
                    onSuccess = listOf(Effect.DealDamage(EntityId(7), 5, DamageType.Fire)),
                    onFail = listOf(Effect.DealDamage(EntityId(7), 10, DamageType.Fire)),
                ),
            ),
            result,
        )
    }

    @Test
    fun rollSaveWithMultipleTargetsScopesEachOnFailToOnlyThatTarget() {
        // Regression test: a naive instantiate() would resolve a nested Ref.EachTarget inside
        // onFail against the FULL original targets list, applying the on-fail status to every
        // target regardless of which one actually failed. Each target's RollSave must only see
        // itself when resolving its own onFail/onSuccess templates.
        val template = EffectTemplate.RollSave(
            target = Ref.EachTarget,
            ability = Ability.Dex,
            dc = 14,
            onFail = listOf(EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("restrained"), expiry = Expiry.Permanent)),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(20), EntityId(10)))
        val result = template.instantiate(state, ctx, cat)

        assertEquals(
            listOf(
                Effect.RollSave(
                    target = EntityId(10),
                    ability = Ability.Dex,
                    dc = 14,
                    source = caster,
                    onFail = listOf(Effect.ApplyStatus(EntityId(10), StatusId("restrained"), expiry = Expiry.Permanent)),
                ),
                Effect.RollSave(
                    target = EntityId(20),
                    ability = Ability.Dex,
                    dc = 14,
                    source = caster,
                    onFail = listOf(Effect.ApplyStatus(EntityId(20), StatusId("restrained"), expiry = Expiry.Permanent)),
                ),
            ),
            result,
        )
    }

    // --- docs/62-effect-cause-trace.md: cause survives recursive instantiate() calls unchanged ---

    @Test
    fun rollSaveThreadsCauseIntoBothOnSuccessAndOnFailBranches() {
        val template = EffectTemplate.RollSave(
            target = Ref.EachTarget,
            ability = Ability.Dex,
            dc = 14,
            onSuccess = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 5, DamageType.Fire)),
            onFail = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 10, DamageType.Fire)),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(7)))
        val cause = EffectCause.FromAction(ActionId("web"), caster)
        val result = template.instantiate(state, ctx, cat, cause = cause)

        val save = result.single() as Effect.RollSave
        assertEquals(cause, (save.onSuccess.single() as Effect.DealDamage).cause, "a save's pass branch shares the same root cause as whatever spawned the save")
        assertEquals(cause, (save.onFail.single() as Effect.DealDamage).cause, "a save's fail branch shares the same root cause as whatever spawned the save")
    }

    @Test
    fun pushThreadsCauseIntoOnWallHit() {
        val template = EffectTemplate.Push(
            target = Ref.EachTarget,
            awayFrom = Ref.Caster,
            distance = 2,
            onWallHit = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 5, DamageType.Bludgeoning)),
        )
        val s = state.copy(entities = listOf(entity(caster, GridPos(5, 5)), entity(EntityId(2), GridPos(6, 5))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        val cause = EffectCause.FromStatus(StatusId("bleed"), bearerId = EntityId(2))
        val result = template.instantiate(s, ctx, cat, cause = cause)

        val push = result.single() as Effect.Push
        assertEquals(cause, (push.onWallHit.single() as Effect.DealDamage).cause)
    }

    // --- Push / Teleport (docs/17-engine-gaps.md 3.1) ---

    @Test
    fun pushComputesDirectionAwayFromTheAwayFromRefsPosition() {
        val template = EffectTemplate.Push(target = Ref.EachTarget, awayFrom = Ref.Caster, distance = 2)
        val s = state.copy(entities = listOf(entity(caster, GridPos(5, 5)), entity(EntityId(2), GridPos(6, 5))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(
            listOf(Effect.Push(EntityId(2), GridPos(1, 0), 2)),
            template.instantiate(s, ctx, cat),
            "the target is one tile east of the caster, so the raw (unnormalized) delta is already a unit step east",
        )
    }

    @Test
    fun pushDeltaIsNotNormalizedAtInstantiateTimeOnlyAtTheHandler() {
        // Deliberately far apart (5 tiles east, 5 tiles south) — instantiate() must pass the raw
        // delta straight through; only Effect.Push's own handler clamps it to a unit step.
        val template = EffectTemplate.Push(target = Ref.EachTarget, awayFrom = Ref.Caster, distance = 1)
        val s = state.copy(entities = listOf(entity(caster, GridPos(0, 0)), entity(EntityId(2), GridPos(5, 5))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(listOf(Effect.Push(EntityId(2), GridPos(5, 5), 1)), template.instantiate(s, ctx, cat))
    }

    @Test
    fun pushWithAnAimPointPushesEveryTargetAlongTheSameSharedDirectionRegardlessOfItsOwnBearingFromTheCaster() {
        // A wide Cone/Pattern can catch targets standing at very different bearings from the caster
        // (here: one due east, one due south). They must all be pushed the same way the action was
        // aimed (caster -> ctx.point), not each one radially away from the caster — that used to
        // scatter a multi-target hit in every direction.
        val template = EffectTemplate.Push(target = Ref.EachTarget, awayFrom = Ref.Caster, distance = 1)
        val s = state.copy(
            entities = listOf(entity(caster, GridPos(5, 5)), entity(EntityId(2), GridPos(6, 5)), entity(EntityId(3), GridPos(5, 6))),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2), EntityId(3)), point = GridPos(6, 5))
        val result = template.instantiate(s, ctx, cat).filterIsInstance<Effect.Push>()

        assertEquals(GridPos(1, 0), result.single { it.target == EntityId(2) }.direction, "pushed along the aim direction, same as if it were alone")
        assertEquals(GridPos(1, 0), result.single { it.target == EntityId(3) }.direction, "pushed along the SAME aim direction, not its own bearing from the caster (which would be (0,1))")
    }

    @Test
    fun pushFallsBackToPerTargetRadialDirectionWhenThereIsNoAimPoint() {
        // No ctx.point at all (e.g. a SelfOnly action) — Push keeps its old away-from-caster-per-target behavior.
        val template = EffectTemplate.Push(target = Ref.EachTarget, awayFrom = Ref.Caster, distance = 1)
        val s = state.copy(
            entities = listOf(entity(caster, GridPos(5, 5)), entity(EntityId(2), GridPos(6, 5)), entity(EntityId(3), GridPos(5, 6))),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2), EntityId(3)))
        val result = template.instantiate(s, ctx, cat).filterIsInstance<Effect.Push>()

        assertEquals(GridPos(1, 0), result.single { it.target == EntityId(2) }.direction)
        assertEquals(GridPos(0, 1), result.single { it.target == EntityId(3) }.direction)
    }

    @Test
    fun pushOnWallHitIsInstantiatedAgainstACtxScopedToJustTheOnePushedTarget() {
        // docs/29-push-on-wall-hit.md: same per-target scoping RollSave's onSuccess/onFail already
        // use — Ref.EachTarget inside onWallHit must mean "the one entity that hit the wall," not
        // every target of the whole action (there are two targets here: EntityId(2) and (3), only
        // (2)'s own Push instance should carry a wall-hit effect aimed back at (2), not (3)).
        val template = EffectTemplate.Push(
            target = Ref.EachTarget,
            awayFrom = Ref.Caster,
            distance = 2,
            onWallHit = listOf(EffectTemplate.DealDamage(Ref.EachTarget, 5, DamageType.Bludgeoning)),
        )
        val s = state.copy(
            entities = listOf(entity(caster, GridPos(5, 5)), entity(EntityId(2), GridPos(6, 5)), entity(EntityId(3), GridPos(5, 6))),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2), EntityId(3)))
        val result = template.instantiate(s, ctx, cat)

        val pushOnTwo = result.filterIsInstance<Effect.Push>().single { it.target == EntityId(2) }
        assertEquals(listOf(Effect.DealDamage(EntityId(2), 5, DamageType.Bludgeoning)), pushOnTwo.onWallHit)
        val pushOnThree = result.filterIsInstance<Effect.Push>().single { it.target == EntityId(3) }
        assertEquals(listOf(Effect.DealDamage(EntityId(3), 5, DamageType.Bludgeoning)), pushOnThree.onWallHit)
    }

    @Test
    fun pushWithNoPositionForTheAwayFromRefProducesNoEffects() {
        val template = EffectTemplate.Push(target = Ref.EachTarget, awayFrom = Ref.Caster, distance = 2)
        val s = state.copy(entities = listOf(Entity(caster, ArchetypeId("dummy"), pos = null, health = null, resources = null, actor = null), entity(EntityId(2), GridPos(6, 5))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(emptyList(), template.instantiate(s, ctx, cat))
    }

    @Test
    fun teleportResolvesWhoAgainstCtxPoint() {
        val template = EffectTemplate.Teleport(who = Ref.Caster)
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(9, 9))
        assertEquals(listOf(Effect.Teleport(caster, GridPos(9, 9))), template.instantiate(state, ctx, cat))
    }

    @Test
    fun teleportWithNoCtxPointProducesNoEffects() {
        val template = EffectTemplate.Teleport(who = Ref.Caster)
        val ctx = ActionCtx(caster, targets = emptyList(), point = null)
        assertEquals(emptyList(), template.instantiate(state, ctx, cat))
    }

    // --- Teleport.LastValidTileInLine (Shield Bash's "dash through the line") ---

    @Test
    fun teleportLastValidTileInLineWalksPastAnOccupiedTileToTheFarthestClearOne() {
        // Aimed at (3,0) — east — but the line's authored length is 4, so the walk must go all the
        // way to (4,0), not stop at the aimed-at tile. An enemy standing at (1,0) is stepped through
        // (it's what the bash just hit, not a permanent obstacle), landing past it.
        val template = EffectTemplate.Teleport(who = Ref.Caster, destination = TeleportDestination.LastValidTileInLine)
        val s = state.copy(entities = listOf(entity(caster, GridPos(0, 0)), entity(EntityId(2), GridPos(1, 0))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)), point = GridPos(3, 0))
        assertEquals(listOf(Effect.Teleport(caster, GridPos(4, 0))), template.instantiate(s, ctx, cat, shape = Shape.Line(length = 4)))
    }

    @Test
    fun teleportLastValidTileInLineStopsBeforeAWallEvenThoughTheLineWouldReachFarther() {
        val template = EffectTemplate.Teleport(who = Ref.Caster, destination = TeleportDestination.LastValidTileInLine)
        val wallEdges = setOf(WallEdge(GridPos(2, 0), Side.East)) // blocks crossing from (2,0) to (3,0)
        val s = state.copy(entities = listOf(entity(caster, GridPos(0, 0))), map = BattleMap(10, 10, wallEdges = wallEdges))
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(3, 0))
        assertEquals(listOf(Effect.Teleport(caster, GridPos(2, 0))), template.instantiate(s, ctx, cat, shape = Shape.Line(length = 4)))
    }

    @Test
    fun teleportLastValidTileInLineBacksUpWhenTheFarthestTileIsStillOccupied() {
        // Nothing blocks the walk itself, but the very last tile in the line (4,0) still has
        // someone on it — must back up to (3,0), the nearest actually-clear tile, never landing on
        // top of another entity.
        val template = EffectTemplate.Teleport(who = Ref.Caster, destination = TeleportDestination.LastValidTileInLine)
        val s = state.copy(entities = listOf(entity(caster, GridPos(0, 0)), entity(EntityId(2), GridPos(4, 0))))
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)), point = GridPos(3, 0))
        assertEquals(listOf(Effect.Teleport(caster, GridPos(3, 0))), template.instantiate(s, ctx, cat, shape = Shape.Line(length = 4)))
    }

    @Test
    fun teleportLastValidTileInLineFallsBackToTheAimedTileWhenTheShapeIsNotALine() {
        // Nothing to walk — Shape.Single carries no length/direction geometry, so this degrades to
        // ActionPoint's plain behavior rather than producing no effect at all.
        val template = EffectTemplate.Teleport(who = Ref.Caster, destination = TeleportDestination.LastValidTileInLine)
        val s = state.copy(entities = listOf(entity(caster, GridPos(0, 0))))
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(3, 0))
        assertEquals(listOf(Effect.Teleport(caster, GridPos(3, 0))), template.instantiate(s, ctx, cat, shape = Shape.Single))
    }

    // --- SpawnEntity / DestroyEntity (docs/17-engine-gaps.md 3.1) ---

    @Test
    fun spawnEntityResolvesPositionAgainstCtxPoint() {
        val template = EffectTemplate.SpawnEntity(ArchetypeId("goblin"), Faction.Enemy, Controller.Human)
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(4, 4))
        assertEquals(
            listOf(Effect.SpawnEntity(ArchetypeId("goblin"), GridPos(4, 4), Faction.Enemy, Controller.Human)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun spawnEntityWithNoCtxPointProducesNoEffects() {
        val template = EffectTemplate.SpawnEntity(ArchetypeId("goblin"), Faction.Enemy, Controller.Human)
        val ctx = ActionCtx(caster, targets = emptyList(), point = null)
        assertEquals(emptyList(), template.instantiate(state, ctx, cat))
    }

    @Test
    fun destroyEntityResolvesTargetRef() {
        val template = EffectTemplate.DestroyEntity(target = Ref.EachTarget)
        val ctx = ActionCtx(caster, targets = listOf(EntityId(5)))
        assertEquals(listOf(Effect.DestroyEntity(EntityId(5))), template.instantiate(state, ctx, cat))
    }

    // --- ApplyStatus.caster / Heal (found missing while authoring real Taunt/healer content) ---

    @Test
    fun applyStatusThreadsTheCasterRefIntoSourceId() {
        val template = EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("taunted"), expiry = Expiry.Permanent, caster = Ref.Caster)
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(
            listOf(Effect.ApplyStatus(EntityId(2), StatusId("taunted"), 1, Expiry.Permanent, sourceId = caster)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun applyStatusWithNoCasterRefLeavesSourceIdNull() {
        val template = EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("burn"), expiry = Expiry.Permanent)
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(
            listOf(Effect.ApplyStatus(EntityId(2), StatusId("burn"), 1, Expiry.Permanent, sourceId = null)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun healResolvesTargetAmountAndOptionalSource() {
        val template = EffectTemplate.Heal(Ref.EachTarget, 5, source = Ref.Caster)
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))
        assertEquals(listOf(Effect.Heal(EntityId(2), 5, source = caster)), template.instantiate(state, ctx, cat))
    }

    // --- docs/63-hazard-tiles.md: SetHazard resolves ctx.point, same as SpawnEntity/Teleport.ActionPoint ---

    @Test
    fun setHazardResolvesCtxPointAndCasterRef() {
        val template = EffectTemplate.SetHazard(de.jackbeback.pocketquest.core.model.HazardId("lava"), source = Ref.Caster)
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(4, 4))
        assertEquals(
            listOf(de.jackbeback.pocketquest.core.model.Effect.SetHazard(GridPos(4, 4), de.jackbeback.pocketquest.core.model.HazardId("lava"), caster, de.jackbeback.pocketquest.core.model.Expiry.Permanent)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun setHazardWithNullHazardResolvesToAClearInstruction() {
        val template = EffectTemplate.SetHazard(hazard = null)
        val ctx = ActionCtx(caster, targets = emptyList(), point = GridPos(4, 4))
        assertEquals(
            listOf(de.jackbeback.pocketquest.core.model.Effect.SetHazard(GridPos(4, 4), null, null, de.jackbeback.pocketquest.core.model.Expiry.Permanent)),
            template.instantiate(state, ctx, cat),
        )
    }

    @Test
    fun setHazardWithNoCtxPointProducesNoEffect() {
        val template = EffectTemplate.SetHazard(de.jackbeback.pocketquest.core.model.HazardId("lava"))
        val ctx = ActionCtx(caster, targets = emptyList(), point = null)
        assertEquals(emptyList(), template.instantiate(state, ctx, cat))
    }

    @Test
    fun healWithNoSourceRefLeavesSourceNull() {
        val template = EffectTemplate.Heal(Ref.Caster, 5)
        val ctx = ActionCtx(caster, targets = emptyList())
        assertEquals(listOf(Effect.Heal(caster, 5, source = null)), template.instantiate(state, ctx, cat))
    }

    private fun entity(id: EntityId, pos: GridPos, faction: Faction, statuses: List<ActiveStatus> = emptyList()) = Entity(
        id = id, archetype = ArchetypeId("dummy"), pos = pos,
        health = Health(10), resources = null, actor = Actor(faction, Controller.Human), statuses = statuses,
    )

    @Test
    fun adjacentEnemiesResolvesToLivingOpposingFactionEntitiesWithinOneTile() {
        val casterEntity = entity(caster, GridPos(5, 5), Faction.Player)
        val adjacentEnemy = entity(EntityId(2), GridPos(6, 5), Faction.Enemy)
        val farEnemy = entity(EntityId(3), GridPos(8, 8), Faction.Enemy)
        val adjacentAlly = entity(EntityId(4), GridPos(5, 6), Faction.Player)
        val adjacentDeadEnemy = Entity(
            id = EntityId(5), archetype = ArchetypeId("dummy"), pos = GridPos(4, 5),
            health = Health(0), resources = null, actor = Actor(Faction.Enemy, Controller.Human),
        )
        val s = state.copy(entities = listOf(casterEntity, adjacentEnemy, farEnemy, adjacentAlly, adjacentDeadEnemy))
        val template = EffectTemplate.DealDamage(Ref.AdjacentEnemies, 1, DamageType.Fire)
        val ctx = ActionCtx(caster, targets = emptyList())

        assertEquals(listOf(Effect.DealDamage(EntityId(2), 1, DamageType.Fire, tags = emptySet())), template.instantiate(s, ctx, cat))
    }

    @Test
    fun statusOnStackRefScalesDamageByAnEntitysLiveStatusStackCountAtCastTime() {
        val guardStacks = ActiveStatus(StatusId("guard"), sourceId = null, linkId = null, stacks = 3, expiry = Expiry.Permanent, appliedAtVersion = 0)
        val casterEntity = entity(caster, GridPos(5, 5), Faction.Player, statuses = listOf(guardStacks))
        val s = state.copy(entities = listOf(casterEntity, entity(EntityId(2), GridPos(6, 5), Faction.Enemy)))
        val template = EffectTemplate.DealDamage(
            target = Ref.EachTarget, amount = 4, damageType = DamageType.Slashing, perStack = 2,
            stacksOf = StackRef.StatusOn(Ref.Caster, StatusId("guard")),
        )
        val ctx = ActionCtx(caster, targets = listOf(EntityId(2)))

        assertEquals(listOf(Effect.DealDamage(EntityId(2), 4 + 2 * 3, DamageType.Slashing, tags = emptySet())), template.instantiate(s, ctx, cat))
    }

    @Test
    fun statusOnStackRefReadsZeroWhenTheEntityDoesNotCarryThatStatus() {
        val s = state.copy(entities = listOf(entity(caster, GridPos(5, 5), Faction.Player)))
        val template = EffectTemplate.DealDamage(
            target = Ref.Caster, amount = 4, damageType = DamageType.Slashing, perStack = 2,
            stacksOf = StackRef.StatusOn(Ref.Caster, StatusId("guard")),
        )
        val ctx = ActionCtx(caster, targets = emptyList())

        assertEquals(listOf(Effect.DealDamage(caster, 4, DamageType.Slashing, tags = emptySet())), template.instantiate(s, ctx, cat))
    }
}
