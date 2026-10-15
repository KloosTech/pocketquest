package de.jackbeback.pocketquest.designer.help

import de.jackbeback.pocketquest.core.model.Ref
import de.jackbeback.pocketquest.core.model.SlotKey
import de.jackbeback.pocketquest.core.model.StackRef
import de.jackbeback.pocketquest.core.model.StatusId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HelpStringsTest {
    @Test
    fun englishCoversEveryKey() {
        assertEquals(emptyList(), EnglishHelp.missingKeys())
    }

    @Test
    fun noEnglishEntryIsBlank() {
        for (key in HelpKey.entries) {
            val e = EnglishHelp.entry(key)
            assertTrue(e.title.isNotBlank() && e.text.isNotBlank(), "$key has a blank title or text")
        }
    }

    @Test
    fun partialLocaleFallsBackToEnglish() {
        val de = object : HelpStrings {
            override val locale = "de"
            override fun entryOrNull(key: HelpKey) = if (key == HelpKey.CostFree) HelpEntry("Frei", "x") else null
        }
        assertEquals(HelpKey.entries - HelpKey.CostFree, de.missingKeys())
        val merged = de.withFallback(EnglishHelp)
        assertEquals("Frei", merged.entry(HelpKey.CostFree).title)
        assertEquals(EnglishHelp.entry(HelpKey.CostMain), merged.entry(HelpKey.CostMain))
        assertEquals(emptyList(), merged.missingKeys())
    }

    @Test
    fun unknownKeyDegradesVisiblyInsteadOfThrowing() {
        val empty = object : HelpStrings {
            override val locale = "xx"
            override fun entryOrNull(key: HelpKey): HelpEntry? = null
        }
        assertTrue(empty.entry(HelpKey.CostMain).text.contains("CostMain"))
    }

    @Test
    fun tooltipTextShowsExampleAndNotEnforcedWarning() {
        val t = HelpEntry("T", "body", example = "ex", notEnforced = "gap").tooltipText()
        assertTrue("Example: ex" in t && "Not enforced: gap" in t)
        assertEquals("T\nbody", HelpEntry("T", "body").tooltipText())
    }

    @Test
    fun slotIsFlaggedInEveryContext() {
        for (c in RefContext.entries) assertEquals(HelpKey.WarnSlotNeverFilled, refOptionHelp(Ref.Slot(SlotKey("x")), c).warning)
    }

    @Test
    fun tickingStatusIsOnlyValidInsideAStatusHook() {
        assertNull(stackOptionHelp(StackRef.TickingStatus, RefContext.StatusHook).warning)
        for (c in listOf(RefContext.Action, RefContext.Hazard, RefContext.MapTrigger)) {
            assertEquals(HelpKey.WarnTickingOutsideStatus, stackOptionHelp(StackRef.TickingStatus, c).warning)
        }
        assertNull(stackOptionHelp(StackRef.StatusOn(Ref.Caster, StatusId("guard")), RefContext.Action).warning)
    }

    @Test
    fun casterAndEachTargetWordingDiffersPerContext() {
        for (ref in listOf(Ref.Caster, Ref.EachTarget)) {
            val keys = RefContext.entries.map { refOptionHelp(ref, it).help }
            assertEquals(RefContext.entries.size, keys.toSet().size)
            assertTrue(RefContext.entries.all { refOptionHelp(ref, it).warning == null })
        }
    }
}
