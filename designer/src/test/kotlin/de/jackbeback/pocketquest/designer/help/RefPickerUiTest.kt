package de.jackbeback.pocketquest.designer.help

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.designer.RefPicker
import de.jackbeback.pocketquest.ui.ink.InkKompoundTheme
import kotlin.test.Test

/** E-03: the picker lists what each option means for the list it sits in, and flags options that do nothing there. */
@OptIn(ExperimentalTestApi::class)
class RefPickerUiTest {
    @Test fun anActionExplainsEachTargetAsTheUnitsItHits() = runComposeUiTest {
        setContent { InkKompoundTheme { CompositionLocalProvider(LocalRefContext provides RefContext.Action) { RefPicker(Ref.Caster, onChange = {}) } } }
        onNodeWithText("Caster").performClick()
        waitForIdle()
        onNodeWithText(EnglishHelp.entry(HelpKey.RefEachTargetAction).text).assertIsDisplayed()
    }

    @Test fun aTriggerExplainsEachTargetAsTheWholeParty() = runComposeUiTest {
        setContent { InkKompoundTheme { CompositionLocalProvider(LocalRefContext provides RefContext.MapTrigger) { RefPicker(Ref.Caster, onChange = {}) } } }
        onNodeWithText("Caster").performClick()
        waitForIdle()
        onNodeWithText(EnglishHelp.entry(HelpKey.RefEachTargetTrigger).text).assertIsDisplayed()
    }

    @Test fun slotIsFlaggedBecauseNothingFillsIt() = runComposeUiTest {
        setContent { InkKompoundTheme { RefPicker(Ref.Caster, onChange = {}) } }
        onNodeWithText("Caster").performClick()
        waitForIdle()
        onAllNodesWithText(EnglishHelp.entry(HelpKey.WarnSlotNeverFilled).text, substring = true).assertCountEquals(1)
    }
}
