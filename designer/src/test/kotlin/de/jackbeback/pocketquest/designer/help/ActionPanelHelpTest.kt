package de.jackbeback.pocketquest.designer.help

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.model.*
import de.jackbeback.pocketquest.designer.ActionPanel
import de.jackbeback.pocketquest.designer.freshCatalog
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ActionPanelHelpTest {
    private val action = ActionDef(
        ActionId("slash"), "Slash", Cost(ActionCost.Main, apCost = 1),
        Targeting(TargetMode.SingleEntity, Range.Melee, Shape.Single), emptyList(),
    )

    @Test fun hoveringTheCostCaptionExplainsTheActionSlots() = runComposeUiTest {
        val catalog = freshCatalog().let { it.copy(actions = it.actions + (action.id to action)) }
        setContent { InkKompoundTheme { ActionPanel(catalog, {}, { _, _ -> }, Modifier.fillMaxSize()) } }
        waitForIdle()
        onNodeWithText("COST").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(1500)
        waitForIdle()
        onNodeWithText("Quick is not a cheaper Main", substring = true).assertIsDisplayed()
    }
}
