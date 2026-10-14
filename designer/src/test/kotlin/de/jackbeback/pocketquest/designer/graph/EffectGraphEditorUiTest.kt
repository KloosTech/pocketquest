package de.jackbeback.pocketquest.designer.graph

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The composable's wiring end to end: render, select a node, edit through the inspector, see the list written back. */
@OptIn(ExperimentalTestApi::class)
class EffectGraphEditorUiTest {
    private fun dmg(n: Int) = EffectTemplate.DealDamage(Ref.EachTarget, n, DamageType.Fire)

    @Test fun rendersEveryNodeAndStartsInSync() = runComposeUiTest {
        setContent { InkKompoundTheme { EffectGraphEditor(listOf(dmg(1), EffectTemplate.ShowMessage("hi")), Catalog(), "action:t", onChange = {}) } }
        onNodeWithText("Deal Damage").assertExists()
        onNodeWithText("Show Message").assertExists()
        onNodeWithText("In sync", substring = true).assertExists()
    }

    @Test fun selectingANodeShowsTheInspectorAndRemoveWritesTheListBack() = runComposeUiTest {
        var effects by mutableStateOf<List<EffectTemplate>>(listOf(dmg(1), EffectTemplate.ShowMessage("hi"), dmg(3)))
        val written = mutableListOf<List<EffectTemplate>>()
        setContent {
            InkKompoundTheme { EffectGraphEditor(effects, Catalog(), "action:t", onChange = { effects = it; written += it }) }
        }
        onAllNodesWithText("SELECTED EFFECT").assertCountEquals(0)
        onNodeWithText("Show Message").performClick()
        onNodeWithText("SELECTED EFFECT").assertExists()
        onNodeWithText("Remove").performClick()
        waitForIdle()
        assertEquals(listOf(listOf(dmg(1), dmg(3))), written.toList())
        onAllNodesWithText("Show Message").assertCountEquals(0)
        onNodeWithText("In sync", substring = true).assertExists()
    }

    @Test fun anExternalChangeRedrawsTheGraph() = runComposeUiTest {
        var effects by mutableStateOf<List<EffectTemplate>>(listOf(dmg(1)))
        setContent { InkKompoundTheme { EffectGraphEditor(effects, Catalog(), "action:t", onChange = {}) } }
        onAllNodesWithText("Show Message").assertCountEquals(0)
        effects = listOf(dmg(1), EffectTemplate.ShowMessage("late"))
        waitForIdle()
        onNodeWithText("Show Message").assertExists()
    }
}
