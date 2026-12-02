package de.jackbeback.pocketquest.ui

import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.ItemDef
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.Modifier
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.core.model.Stat

/**
 * Test-only gear: one item for every [Slot] (two for the rings and a two-handed weapon, so the
 * pairing rules can be exercised), each with a distinct, visible stat change. Kept out of the
 * authored `catalog.json` on purpose — the hosts merge it in via [withDebugGear] only when
 * [DebugHooks.enabled], so a release build never contains it. Ids are prefixed `debug_`.
 */
object DebugContent {
    private fun gear(id: String, name: String, vararg slots: Slot, twoHanded: Boolean = false, mods: List<Modifier>) =
        ItemDef(ItemId("debug_$id"), name, modifiers = mods, twoHanded = twoHanded, validSlots = slots.toSet(), description = "Debug gear for UI tests.")

    val gear: List<ItemDef> = listOf(
        gear("helm", "Debug Helm", Slot.Helm, mods = listOf(Modifier.Add(Stat.ArmorClass, 1))),
        gear("armor", "Debug Armor", Slot.Armor, mods = listOf(Modifier.Add(Stat.ArmorClass, 2))),
        gear("gloves", "Debug Gloves", Slot.Gloves, mods = listOf(Modifier.Add(Stat.Str, 1))),
        gear("legs", "Debug Legs", Slot.Legs, mods = listOf(Modifier.Add(Stat.Con, 1))),
        gear("boots", "Debug Boots", Slot.Boots, mods = listOf(Modifier.Add(Stat.SpeedTiles, 1))),
        gear("amulet", "Debug Amulet", Slot.Amulet, mods = listOf(Modifier.Add(Stat.MaxHp, 4))),
        gear("cloak", "Debug Cloak", Slot.Cloak, mods = listOf(Modifier.Add(Stat.MaxMana, 2))),
        gear("ring_a", "Debug Ring Alpha", Slot.Ring1, Slot.Ring2, mods = listOf(Modifier.Add(Stat.Dex, 1))),
        gear("ring_b", "Debug Ring Beta", Slot.Ring1, Slot.Ring2, mods = listOf(Modifier.Add(Stat.Wis, 1))),
        gear("sword", "Debug Sword", Slot.MainHand, mods = listOf(Modifier.Add(Stat.Str, 1))),
        gear("greatsword", "Debug Greatsword", Slot.MainHand, twoHanded = true, mods = listOf(Modifier.Add(Stat.Str, 2))),
        gear("shield", "Debug Shield", Slot.OffHand, mods = listOf(Modifier.Add(Stat.ArmorClass, 1))),
    )

    val gearIds: List<ItemId> = gear.map { it.id }
}

/** [catalog] plus [DebugContent.gear] — hosts call this only when [DebugHooks.enabled]. */
fun withDebugGear(catalog: Catalog): Catalog = catalog.copy(items = catalog.items + DebugContent.gear.associateBy { it.id })
