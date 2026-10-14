package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.content.CatalogLoader
import de.jackbeback.pocketquest.core.model.AbsorbPool
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageTag
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.StepCondition
import de.jackbeback.pocketquest.core.model.StepRef
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DamagePipelineTest {
    private val retarget = DamageStep.Retarget(StepRef.StatusSource, StepCondition(refWithinTiles = 2))
    private val oneOfEach: List<DamageStep> = listOf(
        retarget,
        DamageStep.Split(StepRef.Attacker, 0.5f),
        DamageStep.Prevent(StepCondition(requiresTags = setOf(DamageTag.Melee))),
        DamageStep.Convert(DamageType.Fire, DamageType.Cold),
        DamageStep.Scale(0.5f, DamageType.Fire),
        DamageStep.Reduce(2),
        DamageStep.Absorb(AbsorbPool.TargetTemp),
        DamageStep.Reflect(0.25f),
    )
    private val catalog: Catalog by lazy { CatalogLoader.parse(File("../content/catalog.json").readText()) }

    @Test fun everyStepSubtypeHasALane() {
        val covered = oneOfEach.map { it::class }.toSet()
        val missing = DamageStep::class.sealedSubclasses.filter { it !in covered }
        assertTrue(missing.isEmpty(), "Decide where $missing runs in the pipeline, add it here and to DamageStep.lane()")
    }

    /** Pinned to Handlers.dealDamage: Retarget+Split run in step 1, Reflect in step 8. */
    @Test fun lanesMatchTheEnginesSteps() {
        assertEquals(
            listOf(1, 1, 2, 3, 4, 5, 6, 8),
            oneOfEach.map { it.lane().ordinal + 1 },
        )
    }

    @Test fun lanesAreInTheEnginesFixedOrder() {
        assertEquals(listOf("Retarget", "Prevent", "Convert", "Scale", "Reduce", "Absorb", "Apply", "After"), PipelineLane.entries.map { it.name })
        PipelineLane.entries.forEachIndexed { i, l -> assertTrue(l.title.startsWith("${i + 1} ·"), l.title) }
    }

    @Test fun everyStepHasAnInformativeSummary() {
        oneOfEach.forEach { assertTrue(it.summary().isNotBlank(), it.title()) }
        assertEquals("Redirect to whoever applied it — if the other is within 2 tiles", retarget.summary())
        assertEquals("Fire → Cold", DamageStep.Convert(DamageType.Fire, DamageType.Cold).summary())
        assertEquals("Any type → Cold", DamageStep.Convert(null, DamageType.Cold).summary())
        assertEquals("Send 50% to the attacker", DamageStep.Split(StepRef.Attacker, 0.5f).summary())
    }

    private fun withSteps(): Catalog {
        val status = catalog.statuses.values.first()
        val second = catalog.statuses.values.drop(1).first()
        val arch = catalog.archetypes.values.first()
        return catalog.copy(
            archetypes = mapOf(arch.id to arch.copy(innateDamageSteps = listOf(DamageStep.Reduce(1)))),
            statuses = mapOf(status.id to status.copy(damageSteps = listOf(DamageStep.Scale(0.5f), retarget)), second.id to second.copy(damageSteps = listOf(DamageStep.Prevent()))),
            features = emptyMap(), items = emptyMap(),
        )
    }

    @Test fun noSelectionShowsEverySourceInCollectionOrder() {
        val cards = pipelineCards(withSteps())
        assertEquals(listOf("Reduce", "Scale", "Retarget", "Prevent"), cards.map { it.step.title() })
        assertEquals(listOf("Archetype", "Status", "Status", "Status"), cards.map { it.source.kind })
    }

    @Test fun aSelectionShowsOnlyWhatThoseSourcesContribute() {
        val c = withSteps()
        val status = c.statuses.keys.first()
        val cards = pipelineCards(c, PipelineSources(statuses = setOf(status)))
        assertEquals(listOf("Scale", "Retarget"), cards.map { it.step.title() })
        assertEquals(listOf(PipelineLane.Scale, PipelineLane.Retarget), cards.map { it.lane })
    }

    @Test fun statusesAreCollectedSortedByIdLikeTheEngine() {
        val c = withSteps()
        val ids = c.statuses.keys.map { it.raw }
        val cards = pipelineCards(c, PipelineSources(statuses = c.statuses.keys))
        val expected = c.statuses.values.sortedBy { it.id.raw }.flatMap { it.damageSteps }.map { it.title() }
        assertEquals(expected, cards.map { it.step.title() }, "ids: $ids")
    }

    @Test fun graphChainsTheEightLanesAndHangsCardsBelowTheirOwnLane() {
        val cards = pipelineCards(withSteps())
        val g = pipelineGraph(cards)
        assertEquals(8 + cards.size, g.nodes.size)
        PipelineLane.entries.zipWithNext().forEach { (a, b) ->
            assertTrue(g.edges.values.any { it.from.node.value == "lane-${a.name}" && it.from.port.value == "next" && it.to.node.value == "lane-${b.name}" }, "$a -> $b")
        }
        assertEquals(7, g.edges.size, "only the lane chain is wired; cards are positioned, not wired")
        cards.forEach { c ->
            val card = g.node(tech.kloos.kompound.graph.model.NodeId("card-${c.id}"))!!
            val lane = g.node(tech.kloos.kompound.graph.model.NodeId("lane-${c.lane.name}"))!!
            assertEquals(lane.position.x, card.position.x, "card ${c.step.title()} is under the wrong lane")
            assertTrue(card.position.y > lane.position.y)
        }
    }

    @Test fun cardsOfOneLaneAreStackedBelowTheirLaneInOrder() {
        val c = withSteps().let { base ->
            val s = base.statuses.values.first()
            base.copy(statuses = mapOf(s.id to s.copy(damageSteps = listOf(DamageStep.Reduce(1), DamageStep.Reduce(2), DamageStep.Reduce(3)))))
        }
        val cards = pipelineCards(c).filter { it.lane == PipelineLane.Reduce }
        val g = pipelineGraph(cards)
        val ys = cards.map { g.node(tech.kloos.kompound.graph.model.NodeId("card-${it.id}"))!!.position.y }
        assertEquals(ys.sorted(), ys)
        assertEquals(ys.size, ys.toSet().size)
        assertTrue(ys.all { it > g.node(tech.kloos.kompound.graph.model.NodeId("lane-Reduce"))!!.position.y })
    }

    @Test fun theRealCatalogsStepsLandInTheirLane() {
        val cards = pipelineCards(catalog)
        assertTrue(cards.isNotEmpty(), "catalog.json has no damage steps — update this test if that is intended")
        cards.forEach { assertEquals(it.step.lane(), it.lane) }
        pipelineGraph(cards) // must not throw
    }

    @Test fun viewRendersAllLanes() = runComposeUiTest {
        setContent { InkKompoundTheme { DamagePipelineView(catalog) } }
        PipelineLane.entries.forEach { onNodeWithText(it.title).assertExists() }
    }
}
