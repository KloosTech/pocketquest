package de.jackbeback.pocketquest.designer.graph

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.EffectTemplate
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import tech.kloos.kompound.graph.KNodeGraph
import tech.kloos.kompound.graph.rememberKGraphState
import tech.kloos.kompound.text.KText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** View mode is a picture that lets the page scroll; edit mode is a full-window editor. */
@OptIn(ExperimentalTestApi::class)
class GraphViewModeTest {
    private fun dmg(n: Int) = EffectTemplate.DealDamage(Ref.EachTarget, n, DamageType.Fire)
    private val effects = listOf(dmg(1), EffectTemplate.ShowMessage("hi"), dmg(3))
    private val inEditor get() = hasAnyAncestor(hasTestTag(FULLSCREEN_EDITOR_TAG))

    @Test fun theWheelOverAPictureScrollsThePage() = runComposeUiTest {
        val scroll = androidx.compose.foundation.ScrollState(0)
        setContent {
            InkKompoundTheme {
                Column(Modifier.height(400.dp).verticalScroll(scroll)) {
                    EffectGraphView(effects, Catalog(), "action:t", onOpen = {})
                    Spacer(Modifier.height(2000.dp))
                    KText("bottom")
                }
            }
        }
        onNodeWithText("Show Message").performMouseInput { scroll(200f, ScrollWheel.Vertical) }
        waitForIdle()
        assertTrue(scroll.value > 0, "the page did not scroll; the picture swallowed the wheel")
    }

    /** The reason the picture exists: a live canvas in a scrolling page takes the wheel itself. If Kompound ever stops doing that this fails, and the shield can go. */
    @Test fun controlAnInteractiveCanvasInThePageEatsTheWheel() = runComposeUiTest {
        val scroll = androidx.compose.foundation.ScrollState(0)
        val graph = EffectGraphCodec.project("t", effects).toKompound()
        setContent {
            InkKompoundTheme {
                Column(Modifier.height(400.dp).verticalScroll(scroll)) {
                    val state = rememberKGraphState(graph)
                    KNodeGraph(state, modifier = Modifier.height(300.dp), readOnly = true) { node -> EffectGraphNode(node, Catalog(), "action:t") }
                    Spacer(Modifier.height(2000.dp))
                }
            }
        }
        onNodeWithText("Show Message").performMouseInput { scroll(200f, ScrollWheel.Vertical) }
        waitForIdle()
        assertEquals(0, scroll.value, "an unshielded canvas let the page scroll, so the shield is no longer needed")
    }

    @Test fun graphModeShowsAPictureAndAnEditButtonNotTheEditor() = runComposeUiTest {
        setContent {
            InkKompoundTheme { EffectsEditorWithGraph(effects, Catalog(), "action:t", onChange = {}) { KText("FORM") } }
        }
        onNodeWithText("Graph").performClick()
        onNodeWithText("Edit graph…").assertExists()
        onAllNodesWithText("Undo").assertCountEquals(0) // the editor toolbar is not on the page
        onAllNodesWithText("Auto layout").assertCountEquals(0)
    }

    @Test fun editOpensAFullWindowEditorAndDoneClosesIt() = runComposeUiTest {
        setContent {
            InkKompoundTheme { EffectsEditorWithGraph(effects, Catalog(), "action:t", onChange = {}) { KText("FORM") } }
        }
        onNodeWithText("Graph").performClick()
        onNodeWithText("Edit graph…").performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Undo") and inEditor).fetchSemanticsNodes().isNotEmpty(), "editor toolbar missing")
        onNodeWithText("Done").performClick()
        waitForIdle()
        onAllNodesWithText("Undo").assertCountEquals(0)
    }

    @Test fun clickingThePictureOpensTheEditorToo() = runComposeUiTest {
        setContent {
            InkKompoundTheme { EffectsEditorWithGraph(effects, Catalog(), "action:t", onChange = {}) { KText("FORM") } }
        }
        onNodeWithText("Graph").performClick()
        onAllNodesWithText("Deal Damage")[0].performClick()
        waitForIdle()
        assertTrue(onAllNodes(hasText("Undo") and inEditor).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun editsInTheFullWindowEditorAreWrittenBackAndShownInThePicture() = runComposeUiTest {
        var list by mutableStateOf<List<EffectTemplate>>(effects)
        setContent {
            InkKompoundTheme { EffectsEditorWithGraph(list, Catalog(), "action:t", onChange = { list = it }) { KText("FORM") } }
        }
        onNodeWithText("Graph").performClick()
        onNodeWithText("Edit graph…").performClick()
        waitForIdle()
        onAllNodes(hasText("Show Message") and inEditor)[0].performClick()
        onNodeWithText("Remove").performClick()
        waitForIdle()
        assertEquals(listOf(dmg(1), dmg(3)), list)
    }

    @Test fun withoutAWriteCallbackThereIsNoEditButton() = runComposeUiTest {
        setContent { InkKompoundTheme { EffectsEditorWithGraph(effects, Catalog(), "action:t") { KText("FORM") } } }
        onNodeWithText("Graph").performClick()
        onAllNodesWithText("Edit graph…").assertCountEquals(0)
    }
}
