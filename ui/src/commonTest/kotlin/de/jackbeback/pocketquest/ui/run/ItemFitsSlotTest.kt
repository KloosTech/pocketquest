package de.jackbeback.pocketquest.ui.run

import de.jackbeback.pocketquest.core.model.ItemDef
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.Slot
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItemFitsSlotTest {
    private fun item(slots: Set<Slot> = emptySet(), consumable: Boolean = false) =
        ItemDef(id = ItemId("i"), name = "i", validSlots = slots, useEffects = if (consumable) listOf(de.jackbeback.pocketquest.core.model.RunEffect.HealParty(5, de.jackbeback.pocketquest.core.model.RunEffectTarget.WholeParty)) else emptyList())

    @Test fun restrictedItemFitsOnlyItsSlots() {
        val ring = item(setOf(Slot.Ring1, Slot.Ring2))
        assertTrue(itemFitsSlot(ring, Slot.Ring2))
        assertFalse(itemFitsSlot(ring, Slot.Helm))
    }

    @Test fun unconstrainedGearFitsAnySlot() = assertTrue(itemFitsSlot(item(), Slot.Boots))

    @Test fun consumableWithoutSlotsIsNeverOfferedAsEquipment() = assertFalse(itemFitsSlot(item(consumable = true), Slot.MainHand))
}
