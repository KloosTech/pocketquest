package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.content.CatalogLoader
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DamagePipelineEditTest {
    private val catalog: Catalog by lazy { CatalogLoader.parse(File("../content/catalog.json").readText()) }
    private val status get() = StepOwner(OwnerKind.Status, catalog.statuses.keys.first().raw)
    private val archetype get() = StepOwner(OwnerKind.Archetype, catalog.archetypes.keys.first().raw)
    private val item get() = StepOwner(OwnerKind.Item, catalog.items.keys.first().raw)
    private val feature get() = StepOwner(OwnerKind.Feature, catalog.features.keys.first().raw)

    // ---- pure catalog edits ----

    @Test fun addReplaceMoveRemoveWorkForEveryOwnerKind() {
        for (owner in listOf(archetype, feature, item, status)) {
            var c = catalog.withDamageSteps(owner, emptyList())
            c = c.addDamageStep(owner, DamageStep.Reduce(1)).addDamageStep(owner, DamageStep.Reduce(2)).addDamageStep(owner, DamageStep.Reduce(3))
            assertEquals(listOf(1, 2, 3), c.damageStepsOf(owner).map { (it as DamageStep.Reduce).flat }, "$owner add")
            c = c.replaceDamageStep(owner, 1, DamageStep.Reduce(20))
            assertEquals(listOf(1, 20, 3), c.damageStepsOf(owner).map { (it as DamageStep.Reduce).flat }, "$owner replace")
            c = c.moveDamageStep(owner, 2, -1)
            assertEquals(listOf(1, 3, 20), c.damageStepsOf(owner).map { (it as DamageStep.Reduce).flat }, "$owner move")
            c = c.removeDamageStep(owner, 0)
            assertEquals(listOf(3, 20), c.damageStepsOf(owner).map { (it as DamageStep.Reduce).flat }, "$owner remove")
        }
    }

    @Test fun movingPastTheEndsAndBadIndicesAreNoOps() {
        val o = status
        val c = catalog.withDamageSteps(o, listOf(DamageStep.Reduce(1), DamageStep.Reduce(2)))
        assertEquals(c, c.moveDamageStep(o, 0, -1))
        assertEquals(c, c.moveDamageStep(o, 1, 1))
        assertEquals(c, c.removeDamageStep(o, 5))
        assertEquals(c, c.replaceDamageStep(o, -1, DamageStep.Prevent()))
    }

    @Test fun editsDoNotTouchOtherOwnersOrOtherFields() {
        val o = status
        val before = catalog
        val after = before.addDamageStep(o, DamageStep.Prevent())
        assertEquals(before.statuses.values.first().copy(damageSteps = before.statuses.values.first().damageSteps + DamageStep.Prevent()), after.statuses.getValue(before.statuses.keys.first()))
        assertEquals(before.copy(statuses = before.statuses - before.statuses.keys.first()), after.copy(statuses = after.statuses - after.statuses.keys.first()))
    }

    @Test fun aMissingOwnerIsNotResurrected() {
        val ghost = StepOwner(OwnerKind.Status, "no-such-status")
        assertEquals(catalog, catalog.addDamageStep(ghost, DamageStep.Prevent()))
        assertEquals(emptyList(), catalog.damageStepsOf(ghost))
    }

    @Test fun everyLaneButApplyStartsAsAStepOfThatLane() {
        PipelineLane.entries.forEach { lane ->
            val s = defaultStepFor(lane)
            if (lane == PipelineLane.Apply) assertEquals(null, s) else assertEquals(lane, s!!.lane())
        }
    }

    @Test fun theTypeDropdownOffersEveryStepType() {
        val offered = allDefaultSteps().map { it::class }.toSet()
        assertEquals(DamageStep::class.sealedSubclasses.toSet(), offered)
    }

    // ---- parsing ----

    @Test fun parsers() {
        assertEquals(Parsed.Ok(null), parseOptionalInt(""))
        assertEquals(Parsed.Ok(3), parseOptionalInt("3"))
        assertEquals(Parsed.Invalid, parseOptionalInt("-1"))
        assertEquals(Parsed.Invalid, parseOptionalInt("x"))
        assertEquals(Parsed.Ok(0.5f), parseFraction("0.5"))
        assertEquals(Parsed.Invalid, parseFraction("1.5"))
        assertEquals(Parsed.Ok(0f), parseFraction("0."), "typing 0. on the way to 0.5 applies 0 for a moment; harmless because the field keeps its own text")
        assertEquals(Parsed.Invalid, parseFraction("."))
        assertEquals(Parsed.Ok(2f), parseFactor("2"))
        assertEquals("0.5", formatNumber(0.5f))
        assertEquals("2", formatNumber(2f))
    }

    // ---- the view, end to end ----

    /** The tab shows a picture; the interactive canvas, add buttons and inspector live in the full-window editor. */
    private fun androidx.compose.ui.test.ComposeUiTest.openEditor() {
        onNodeWithText("Edit pipeline…").performClick()
        waitForIdle()
    }
    private val inEditor get() = hasAnyAncestor(hasTestTag(FULLSCREEN_EDITOR_TAG))

    @Test fun addingAStepFromALaneWritesItToTheChosenOwnerAndSelectsIt() = runComposeUiTest {
        // the add target defaults to the owner of the first card shown, else the first source in the picker
        var c by mutableStateOf(catalog)
        val owner = pipelineCards(c).firstOrNull()?.owner ?: c.stepOwners().first()
        val writes = mutableListOf<Catalog>()
        setContent { InkKompoundTheme { DamagePipelineView(c, onCatalogChange = { c = it; writes += it }) } }
        openEditor()
        // lane order: Retarget, Prevent, Convert, Scale, Reduce, ... -> the 5th "+ Add step" is Reduce
        onAllNodesWithText("+ Add step")[4].performClick()
        waitForIdle()
        assertTrue(writes.isNotEmpty(), "nothing written")
        val added = c.damageStepsOf(owner)
        assertTrue(added.any { it is DamageStep.Reduce }, "Reduce step not added: $added")
        onNodeWithText("Remove step").assertExists()
        onNodeWithText("SELECTED STEP", substring = true).assertExists()
    }

    @Test fun removingTheSelectedStepWritesTheCatalogBack() = runComposeUiTest {
        val owner = status
        var c by mutableStateOf(catalog.withDamageSteps(owner, listOf(DamageStep.Convert(null, DamageType.Cold))))
        setContent { InkKompoundTheme { DamagePipelineView(c, onCatalogChange = { c = it }) } }
        openEditor()
        // exact match: the lane title is "3 · Convert", so this is the card — the one inside the editor, not the picture behind it
        onAllNodes(hasText("Convert") and inEditor)[0].performClick()
        waitForIdle()
        onNodeWithText("Remove step").performClick()
        waitForIdle()
        assertEquals(emptyList(), c.damageStepsOf(owner))
        onAllNodesWithText("Remove step").assertCountEquals(0)
    }

    @Test fun readOnlyViewOffersNoEditing() = runComposeUiTest {
        setContent { InkKompoundTheme { DamagePipelineView(catalog) } }
        onAllNodesWithText("+ Add step").assertCountEquals(0)
        onAllNodesWithText("Edit pipeline…").assertCountEquals(0)
    }

    @Test fun theTabItselfHasNoAddButtonsOnlyTheEditorDoes() = runComposeUiTest {
        setContent { InkKompoundTheme { DamagePipelineView(catalog, onCatalogChange = {}) } }
        onAllNodesWithText("+ Add step").assertCountEquals(0)
        openEditor()
        assertTrue(onAllNodes(hasText("+ Add step") and inEditor).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun doneClosesTheEditor() = runComposeUiTest {
        setContent { InkKompoundTheme { DamagePipelineView(catalog, onCatalogChange = {}) } }
        openEditor()
        onNodeWithText("Done").performClick()
        waitForIdle()
        onAllNodesWithText("Done").assertCountEquals(0)
    }
}
