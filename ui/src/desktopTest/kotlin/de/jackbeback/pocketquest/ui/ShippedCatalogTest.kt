package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.content.CatalogLoader
import de.jackbeback.pocketquest.core.content.CatalogValidator
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.progression.createChampion
import de.jackbeback.pocketquest.core.progression.toFreshPartyMember
import de.jackbeback.pocketquest.core.meta.ChampionId
import de.jackbeback.pocketquest.core.meta.MetaState
import de.jackbeback.pocketquest.core.rules.action.allActions
import de.jackbeback.pocketquest.core.run.toEntity
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The catalog the game actually ships: it must validate, and a fresh player champion must carry its signature actions on starting gear (docs/65). */
class ShippedCatalogTest {
    private val catalog: Catalog by lazy { CatalogLoader.parse(File("../content/catalog.json").readText()) }

    @Test fun shippedCatalogValidates() {
        CatalogValidator.validate(catalog)
    }

    @Test fun aFreshWarriorGetsItsSignatureActionsFromStartingGear() {
        val warrior = catalog.archetypes.values.first { it.isPlayerCharacter }
        assertTrue(warrior.startingEquipment.isNotEmpty(), "player archetypes start with gear")
        val meta = createChampion(MetaState(), ChampionId("c1"), "Test", warrior.id, cat = catalog)
        val member = meta.roster.getValue(ChampionId("c1")).toFreshPartyMember(catalog)
        val actions = member.toEntity(catalog).allActions(catalog)
        assertTrue(actions.size > warrior.actions.size, "gear adds actions beyond the archetype's own ($actions)")
        assertEquals(Controller.Human, member.controller)
    }
}
