package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.content.CatalogLoader
import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.AiProfileId
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.DiceSpec
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Expiry
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GateId
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.HazardDef
import de.jackbeback.pocketquest.core.model.HazardId
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.TileType
import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.full.withNullability
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class EffectGraphCodecTest {
    private val dmg = EffectTemplate.DealDamage(Ref.EachTarget, 4, DamageType.Fire)
    private val status = EffectTemplate.ApplyStatus(Ref.EachTarget, StatusId("burning"), expiry = Expiry.Permanent)

    /** One instance of every [EffectTemplate] subtype; [everySubtypeIsCovered] fails when a new one is added without a line here. */
    private val oneOfEach: List<EffectTemplate> = listOf(
        dmg,
        status,
        EffectTemplate.RollAttack(Ref.Caster, Ref.EachTarget, 2, damage = DiceSpec(1, 8), damageType = DamageType.Slashing, hits = 3),
        EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onSuccess = listOf(dmg), onFail = listOf(dmg, status)),
        EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 2, onWallHit = listOf(dmg)),
        EffectTemplate.Teleport(Ref.Caster),
        EffectTemplate.SpawnEntity(ArchetypeId("brute"), Faction.Player, Controller.Ai(AiProfileId("aggressive"))),
        EffectTemplate.DestroyEntity(Ref.EachTarget),
        EffectTemplate.Heal(Ref.Caster, 3),
        EffectTemplate.ShowMessage("Boom"),
        EffectTemplate.RemoveStatus(Ref.EachTarget, StatusId("burning")),
        EffectTemplate.OpenGate(GateId("g1")),
        EffectTemplate.SetTerrain(GridPos(1, 2), TileType.Floor),
        EffectTemplate.SetHazard(HazardId("fire")),
    )

    private fun roundTrip(effects: List<EffectTemplate>) {
        val graph = EffectGraphCodec.project("test", effects)
        val result = EffectGraphCodec.compile(graph)
        assertEquals(emptyList(), result.problems.map { it.message })
        assertEquals(effects, result.effects)
    }

    @Test fun emptyEffectList() = roundTrip(emptyList())
    @Test fun singleEffect() = roundTrip(listOf(dmg))
    @Test fun everySubtype() = roundTrip(oneOfEach)
    @Test fun everySubtypeAlone() = oneOfEach.forEach { roundTrip(listOf(it)) }

    @Test fun nestedBranchesInBranches() = roundTrip(
        listOf(
            EffectTemplate.RollSave(
                Ref.EachTarget, Ability.Con, 12,
                onSuccess = listOf(EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 1, onWallHit = listOf(dmg, dmg)), dmg),
                onFail = listOf(EffectTemplate.RollSave(Ref.EachTarget, Ability.Wis, 10, onFail = listOf(status)), status),
            ),
            EffectTemplate.ShowMessage("after the fork"),
        ),
    )

    @Test fun everySubtypeIsCovered() {
        val covered = oneOfEach.map { it::class }.toSet()
        val missing = EffectTemplate::class.sealedSubclasses.filter { it !in covered }
        assertTrue(missing.isEmpty(), "Add a fixture (and, if it nests effects, a port) for: $missing")
    }

    /** A new nested `List<EffectTemplate>` field needs a port in [outputPorts]/[shell]; without one the codec would silently flatten or lose it. */
    @Test fun onlyKnownFieldsNestEffects() {
        val known = mapOf<KClass<*>, Set<String>>(
            EffectTemplate.RollSave::class to setOf("onSuccess", "onFail"),
            EffectTemplate.Push::class to setOf("onWallHit"),
        )
        for (sub in EffectTemplate::class.sealedSubclasses) {
            val nesting = sub.memberProperties.filter { p ->
                val t = p.returnType.withNullability(false)
                t.classifier == List::class && t.arguments.singleOrNull()?.type?.classifier == EffectTemplate::class
            }.map { it.name }.toSet()
            assertEquals(known[sub] ?: emptySet(), nesting, "${sub.simpleName}: nested effect fields changed — update the codec")
        }
    }

    @Test fun nodeIdsAreDeterministicPaths() {
        val g = EffectGraphCodec.project("t", listOf(dmg, EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onFail = listOf(dmg, status))))
        assertEquals(listOf(START, "0", "1", "1.fail.0", "1.fail.1"), g.nodes.map { it.id })
        assertEquals(g, EffectGraphCodec.project("t", listOf(dmg, EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onFail = listOf(dmg, status)))))
        assertTrue(g.edges.any { it.from == FxPort("1", PORT_FAIL) && it.to == "1.fail.0" })
        assertTrue(g.edges.any { it.from == FxPort("0", PORT_NEXT) && it.to == "1" })
    }

    @Test fun nodesHoldShellsNotNestedLists() {
        val g = EffectGraphCodec.project("t", listOf(EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onSuccess = listOf(dmg))))
        val save = g.nodes.single { it.id == "0" }.template as EffectTemplate.RollSave
        assertEquals(emptyList(), save.onSuccess)
        assertEquals(emptyList(), save.onFail)
    }

    @Test fun orderFollowsWiresNotNodeListOrder() {
        val g = EffectGraphCodec.project("t", listOf(dmg, status, EffectTemplate.ShowMessage("x")))
        val shuffled = g.copy(nodes = g.nodes.reversed(), edges = g.edges.reversed())
        assertEquals(listOf(dmg, status, EffectTemplate.ShowMessage("x")), EffectGraphCodec.compile(shuffled).effects)
    }

    // ---- problems: never silent, always name the node ----

    private fun problems(g: EffectGraph) = EffectGraphCodec.compile(g).also { assertEquals(null, it.effects) }.problems

    private val base get() = EffectGraphCodec.project("t", listOf(dmg, status))

    @Test fun orphanNode() {
        val g = base.copy(nodes = base.nodes + FxNode("lonely", dmg))
        assertEquals(listOf(GraphProblem.Orphan("lonely")), problems(g))
    }

    @Test fun disconnectedTailIsOrphan() {
        val g = base.copy(edges = base.edges.filterNot { it.from == FxPort("0", PORT_NEXT) })
        assertEquals(listOf(GraphProblem.Orphan("1")), problems(g))
    }

    @Test fun fanOut() {
        val g = base.copy(edges = base.edges + FxEdge("extra", FxPort("0", PORT_NEXT), "1"))
        assertTrue(GraphProblem.FanOut(FxPort("0", PORT_NEXT)) in problems(g))
    }

    @Test fun fanIn() {
        val g = EffectGraphCodec.project("t", listOf(dmg, status)).let { it.copy(edges = it.edges + FxEdge("extra", FxPort(START, PORT_OUT), "1")) }
        assertTrue(GraphProblem.FanIn("1") in problems(g))
    }

    @Test fun cycle() {
        val g = base.copy(edges = base.edges + FxEdge("back", FxPort("1", PORT_NEXT), "0"))
        assertTrue(problems(g).any { it is GraphProblem.Cycle || it is GraphProblem.FanIn })
    }

    @Test fun missingStart() {
        val g = base.copy(nodes = base.nodes.filterNot { it.isStart }, edges = emptyList())
        assertTrue(GraphProblem.MissingStart() in problems(g))
    }

    @Test fun multipleStarts() {
        val g = base.copy(nodes = base.nodes + FxNode("start2", null))
        assertTrue(problems(g).any { it is GraphProblem.MultipleStarts })
    }

    @Test fun duplicateNodeId() {
        val g = base.copy(nodes = base.nodes + FxNode("0", dmg))
        assertTrue(GraphProblem.DuplicateNodeId("0") in problems(g))
    }

    @Test fun unknownNodeAndPort() {
        assertTrue(problems(base.copy(edges = base.edges + FxEdge("e1", FxPort("0", PORT_NEXT), "ghost"))).any { it is GraphProblem.UnknownNode })
        assertTrue(problems(base.copy(edges = base.edges + FxEdge("e2", FxPort("0", PORT_FAIL), "1"))).any { it is GraphProblem.UnknownPort })
    }

    @Test fun wireIntoStart() {
        assertTrue(problems(base.copy(edges = base.edges + FxEdge("e3", FxPort("1", PORT_NEXT), START))).any { it is GraphProblem.WireIntoStart })
    }

    @Test fun reportsEveryProblemNotJustTheFirst() {
        val g = base.copy(nodes = base.nodes + FxNode("lonely", dmg), edges = base.edges + FxEdge("extra", FxPort("0", PORT_NEXT), "1"))
        val kinds = problems(g).map { it::class }.toSet()
        assertTrue(GraphProblem.Orphan::class in kinds && GraphProblem.FanOut::class in kinds, "got $kinds")
    }

    // ---- the real catalog ----

    /** `designer/` is the test working directory. */
    private val catalogFile = File("../content/catalog.json")

    @Test fun everyEffectListInTheCatalogRoundTrips() {
        val catalog = CatalogLoader.parse(catalogFile.readText())
        val lists = buildList<Pair<String, List<EffectTemplate>>> {
            catalog.actions.forEach { (id, a) -> add("action:${id.raw}" to a.effects) }
            catalog.statuses.forEach { (id, s) ->
                add("status:${id.raw}/onTurnStart" to s.onTurnStart)
                add("status:${id.raw}/onMoved" to s.onMoved)
                add("status:${id.raw}/onDeath" to s.onDeath)
                add("status:${id.raw}/onHitByAttack" to s.onHitByAttack)
            }
            catalog.hazards.forEach { (id, h) -> HazardDef.Hook.entries.forEach { hook -> add("hazard:${id.raw}/$hook" to h.effectsFor(hook)) } }
            catalog.maps.forEach { (id, m) -> m.triggers.forEach { t -> add("map:${id.raw}/trigger:${t.id}" to t.effects) } }
        }
        assertTrue(lists.isNotEmpty(), "catalog.json yielded no effect lists — wrong path?")
        var nonEmpty = 0
        for ((owner, effects) in lists) {
            val result = EffectGraphCodec.compile(EffectGraphCodec.project(owner, effects))
            if (result.problems.isNotEmpty()) fail("$owner: ${result.problems.map { it.message }}")
            assertEquals(effects, result.effects, owner)
            if (effects.isNotEmpty()) nonEmpty++
        }
        assertNotNull(nonEmpty.takeIf { it > 0 }, "no non-empty effect list exercised")
    }
}
