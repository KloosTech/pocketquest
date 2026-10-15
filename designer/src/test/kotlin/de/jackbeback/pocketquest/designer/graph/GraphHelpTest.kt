package de.jackbeback.pocketquest.designer.graph

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.designer.help.EnglishHelp
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.entry
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GraphHelpTest {
    private val save = EffectTemplate.RollSave(Ref.EachTarget, de.jackbeback.pocketquest.core.model.Ability.Dex, 12)
    private val push = EffectTemplate.Push(Ref.EachTarget, Ref.Caster, 2)

    @Test fun everyOutputPortAGraphCanHaveIsExplained() {
        for (t in listOf(save, push, EffectTemplate.ShowMessage("x"))) {
            for (port in outputPorts(t)) assertNotNull(portHelpKey(port), "no help for port $port of ${t::class.simpleName}")
        }
        assertNotNull(portHelpKey(PORT_OUT))
    }

    @Test fun everyEffectKindHasHelpAndAGroupHeaderColour() {
        val kinds = listOf(
            EffectTemplate.DealDamage(Ref.Caster, 1, DamageType.Fire), EffectTemplate.ApplyStatus(Ref.Caster, StatusId("a"), 1, de.jackbeback.pocketquest.core.model.Expiry.Permanent),
            save, push, EffectTemplate.ShowMessage("x"), EffectTemplate.SetHazard(null),
        )
        for (t in kinds) {
            assertTrue(EnglishHelp.entry(t.helpKey()).text.isNotBlank())
            assertEquals(t.group().color(), t.accent())
        }
    }

    @Test fun everyGroupHasADistinctColourExceptStartMatchingBranch() {
        val colours = FxGroup.entries.filter { it != FxGroup.Start }.map { it.color() }
        assertEquals(colours.size, colours.toSet().size)
    }

    @Test fun nodeTooltipHasTheFullSummaryAndEveryPort() {
        val long = "Invalid reference: status 'ghost' does not exist in this catalog and that is a long sentence that would clip"
        val text = nodeTooltipText(EnglishHelp, save, long)
        assertTrue(long in text)
        assertTrue("Success: " in text && "Fail: " in text && "Then: " in text)
        assertTrue("Wall hit" !in text)
        assertTrue("Wall hit: " in nodeTooltipText(EnglishHelp, push, "x"))
    }

    @Test fun legendListsEveryColourGroupAndThePortMeanings() = runComposeUiTest {
        setContent { InkKompoundTheme { GraphLegend() } }
        for (g in FxGroup.entries) onNodeWithText(EnglishHelp.entry(g.help).title, substring = true).assertIsDisplayed()
        onNodeWithText(EnglishHelp.entry(HelpKey.PortFail).text, substring = true).assertIsDisplayed()
        onNodeWithText(EnglishHelp.entry(HelpKey.LegendWires).text, substring = true).assertIsDisplayed()
    }

    @Test fun theLegendButtonShowsAndHidesTheLegendInThePanel() = runComposeUiTest {
        setContent {
            InkKompoundTheme {
                EffectsEditorWithGraph(listOf(save), Catalog(), "action:t", onChange = {}) {}
            }
        }
        onNodeWithText("Graph").performClick()
        waitForIdle()
        onNodeWithText("Legend").performClick()
        waitForIdle()
        onNodeWithTag(GRAPH_LEGEND_TAG).assertIsDisplayed()
        onNodeWithText("Legend").performClick()
        waitForIdle()
        assertTrue(onAllLegends() == 0)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.onAllLegends() =
        onAllNodesWithTag(GRAPH_LEGEND_TAG).fetchSemanticsNodes().size
}
