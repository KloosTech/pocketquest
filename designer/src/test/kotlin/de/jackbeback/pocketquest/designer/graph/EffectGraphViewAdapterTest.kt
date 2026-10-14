package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.content.CatalogLoader
import de.jackbeback.pocketquest.core.model.Ability
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EffectGraphViewAdapterTest {
    private val dmg = EffectTemplate.DealDamage(Ref.EachTarget, 4, DamageType.Fire)

    @Test fun portsAndEdgesSurviveTheConversion() {
        val fx = EffectGraphCodec.project("t", listOf(EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onFail = listOf(dmg)), dmg))
        val g = fx.toKompound()
        assertEquals(fx.nodes.size, g.nodes.size)
        assertEquals(fx.edges.size, g.edges.size)
        val save = g.nodes.values.single { it.id.value == "0" }
        assertEquals(listOf("in", "success", "fail", "next"), save.ports.map { it.id.value })
    }

    @Test fun layoutGivesEveryNodeItsOwnPosition() {
        val g = EffectGraphCodec.project("t", listOf(EffectTemplate.RollSave(Ref.EachTarget, Ability.Dex, 13, onSuccess = listOf(dmg), onFail = listOf(dmg, dmg)), dmg)).toKompound()
        val positions = g.nodes.values.map { it.position }
        assertEquals(positions.size, positions.toSet().size, "overlapping nodes: $positions")
    }

    @Test fun everyCatalogActionConverts() {
        val catalog = CatalogLoader.parse(File("../content/catalog.json").readText())
        assertTrue(catalog.actions.isNotEmpty())
        for ((id, a) in catalog.actions) EffectGraphCodec.project("action:${id.raw}", a.effects).toKompound()
    }
}
