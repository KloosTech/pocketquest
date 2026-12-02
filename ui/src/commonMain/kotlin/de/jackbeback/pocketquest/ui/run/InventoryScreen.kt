package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import de.jackbeback.pocketquest.ui.describeModifiers
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.meta.MetaState
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Equipment
import de.jackbeback.pocketquest.core.model.ItemInstance
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.core.progression.MetaEquipmentTransactionResult
import de.jackbeback.pocketquest.core.progression.equipFromStash
import de.jackbeback.pocketquest.core.progression.toFreshPartyMember
import de.jackbeback.pocketquest.core.progression.unequipToStash
import de.jackbeback.pocketquest.core.rules.equipment.EquipRejection
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.run.EquipmentTransactionRejection
import de.jackbeback.pocketquest.core.run.EquipmentTransactionResult
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.equipFromInventory
import de.jackbeback.pocketquest.core.run.toEntity
import de.jackbeback.pocketquest.core.run.unequipToInventory
import de.jackbeback.pocketquest.core.run.useItemFromInventory
import de.jackbeback.pocketquest.ui.DebugContent
import de.jackbeback.pocketquest.ui.DebugHooks
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import tech.kloos.kompound.text.KText

/**
 * docs/47-inventory-screen.md — reachable from both the in-run battle menu ([run] non-null: reads/
 * writes [RunState.inventory] + `PartyMember.equipment`) and the Hub ([run] null: reads/writes
 * [MetaState.stash] + `ChampionRecord.equipment`). The two pools never cross at runtime — this
 * composable just picks which one to hand [EquipmentScreen], the underlying screens are otherwise
 * independent.
 */
@Composable
fun InventoryScreen(run: RunState?, meta: MetaState, catalog: Catalog, onRunUpdated: (RunState) -> Unit, onMetaUpdated: (MetaState) -> Unit, onBack: () -> Unit) {
    if (run != null) {
        val actors = run.party.map { it.toActor(catalog) }
        EquipmentScreen(
            actors = actors, pool = run.inventory.items, poolTitle = "Bag", emptyPoolText = "Bag is empty.", catalog = catalog,
            onEquip = { actorId, slot, picked ->
                val member = run.party.first { it.memberId.raw == actorId }.memberId
                val result = if (picked == null) unequipToInventory(run, member, slot, catalog) else equipFromInventory(run, member, slot, picked, catalog)
                when (result) {
                    is EquipmentTransactionResult.Applied -> { onRunUpdated(result.run); null }
                    is EquipmentTransactionResult.Rejected -> describeRejection(result.reasons)
                }
            },
            // docs/47: Use is mid-run only — RunEffect.HealParty/DamageParty target run.party, which
            // doesn't exist at the Hub, so the stash side passes no itemAction at all.
            debugGrant = { onRunUpdated(run.copy(inventory = DebugContent.gearIds.fold(run.inventory) { inv, id -> inv.plus(id) })) },
            itemAction = { item -> if (catalog.itemDef(item.def).useEffects.isNotEmpty()) "Use" to { onRunUpdated(useItemFromInventory(run, item.def, catalog)) } else null },
            onBack = onBack,
        )
    } else {
        val actors = meta.roster.values.map { record ->
            val member = record.toFreshPartyMember(catalog)
            EquipmentActor(record.id.raw, record.name, record.archetype, record.equipment, member.toEquipmentStats(catalog))
        }
        EquipmentScreen(
            actors = actors, pool = meta.stash.items, poolTitle = "Stash", emptyPoolText = "Stash is empty.", catalog = catalog,
            onEquip = { actorId, slot, picked ->
                val championId = meta.roster.keys.first { it.raw == actorId }
                val result = if (picked == null) unequipToStash(meta, championId, slot, catalog) else equipFromStash(meta, championId, slot, picked, catalog)
                when (result) {
                    is MetaEquipmentTransactionResult.Applied -> { onMetaUpdated(result.meta); null }
                    is MetaEquipmentTransactionResult.Rejected -> describeRejection(result.reasons)
                }
            },
            debugGrant = { onMetaUpdated(meta.copy(stash = DebugContent.gearIds.fold(meta.stash) { inv, id -> inv.plus(id) })) },
            itemAction = { null },
            onBack = onBack,
        )
    }
}

/** docs/65: the name with its upgrade count, e.g. `Sword +2`. */
internal fun instanceLabel(instance: ItemInstance, catalog: Catalog): String =
    catalog.itemDef(instance.def).name + if (instance.upgradeCount > 0) " +${instance.upgradeCount}" else ""

/** One character as the equipment screen sees them — the same shape for a mid-run party member and a Hub champion, so the screen never knows which pool it is editing. */
private class EquipmentActor(val id: String, val name: String, val archetype: ArchetypeId, val equipment: Equipment, val stats: EquipmentStats)

private fun PartyMember.toActor(catalog: Catalog) = EquipmentActor(memberId.raw, name, archetype, equipment, toEquipmentStats(catalog))

/** Derived, never stored (AGENTS rule 5): the live numbers a character would take into the next fight. */
internal fun PartyMember.toEquipmentStats(catalog: Catalog): EquipmentStats {
    val s = toEntity(catalog).stats(catalog)
    return EquipmentStats(hp = hp.coerceAtMost(s.maxHp), maxHp = s.maxHp, mana = mana, maxMana = s.maxMana, armorClass = s.armorClass, speed = s.speedTiles)
}

/**
 * Dark paper-doll screen: pick a character, tap a slot, pick from [pool] (or unequip). [onEquip]
 * performs the real transaction and returns an error message to show, or null on success — all the
 * rules (attunement, two-handed pairing, slot validity) stay in `:core`, this only presents them.
 * [itemAction] optionally offers a button (label to action) per bag item, e.g. Use.
 */
@Composable
private fun EquipmentScreen(
    actors: List<EquipmentActor>,
    pool: List<ItemInstance>,
    poolTitle: String,
    emptyPoolText: String,
    catalog: Catalog,
    onEquip: (actorId: String, Slot, ItemInstance?) -> String?,
    itemAction: (ItemInstance) -> Pair<String, () -> Unit>?,
    /** Debug builds only: drops one of every test item into the pool (see [DebugContent]). */
    debugGrant: () -> Unit,
    onBack: () -> Unit,
) {
    var selectedId by remember { mutableStateOf(actors.firstOrNull()?.id) }
    var pickingSlot by remember { mutableStateOf<Slot?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val actor = actors.firstOrNull { it.id == selectedId } ?: actors.firstOrNull()
    val sprite by produceState<ImageBitmap?>(null, actor?.archetype) {
        val spriteId = actor?.let { catalog.archetype(it.archetype).spriteId }
        value = spriteId?.let { GameAssetManifest.load().prop(it) }?.let { GameSpriteLoader.load(it.file) }
    }

    Box(modifier = Modifier.fillMaxSize().background(STONE)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KText("EQUIPMENT", textStyle = TextStyle(color = GOLD, fontSize = 24.sp), modifier = Modifier.weight(1f))
                GoldButton("Back", onClick = onBack)
            }
            Spacer(Modifier.height(12.dp))
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (actors.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        actors.forEach { GoldButton(it.name, selected = it.id == actor?.id) { selectedId = it.id; pickingSlot = null; message = null } }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (actor == null) {
                    KText("No characters yet.", textStyle = TextStyle(color = STEEL, fontSize = 14.sp))
                } else {
                    EquipmentPanel(actor.equipment, catalog, sprite, actor.stats, pickingSlot, onSlotClick = { slot -> pickingSlot = slot; message = null })
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    KText(it, textStyle = TextStyle(color = Color(0xFFE05A5A), fontSize = 13.sp))
                }
                Spacer(Modifier.height(20.dp))
                KText(poolTitle.uppercase(), textStyle = TextStyle(color = GOLD, fontSize = 14.sp))
                if (DebugHooks.enabled) {
                    Spacer(Modifier.height(6.dp))
                    GoldButton("Debug: Add all gear", onClick = debugGrant)
                }
                Spacer(Modifier.height(6.dp))
                val counts = pool.groupingBy { it }.eachCount()
                if (counts.isEmpty()) KText(emptyPoolText, textStyle = TextStyle(color = STEEL, fontSize = 13.sp))
                counts.forEach { (instance, count) ->
                    val action = itemAction(instance)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                        KText("${instanceLabel(instance, catalog)}${if (count > 1) " ×$count" else ""}", textStyle = TextStyle(color = PARCHMENT, fontSize = 14.sp), modifier = Modifier.weight(1f))
                        if (action != null) GoldButton(action.first, onClick = action.second)
                    }
                }
            }
        }

        val slot = pickingSlot
        if (slot != null && actor != null) {
            SlotPicker(
                slot = slot, equipped = actor.equipment.slots[slot], pool = pool, catalog = catalog,
                onPick = { picked -> message = onEquip(actor.id, slot, picked); pickingSlot = null },
                onDismiss = { pickingSlot = null },
            )
        }
    }
}

/** Bottom sheet over a scrim: every pool item that may go in [slot], plus "Unequip" when the slot is filled. */
@Composable
private fun SlotPicker(slot: Slot, equipped: ItemInstance?, pool: List<ItemInstance>, catalog: Catalog, onPick: (ItemInstance?) -> Unit, onDismiss: () -> Unit) {
    val eligible = pool.distinct().filter { item -> itemFitsSlot(catalog.itemDef(item.def), slot) }
    Box(modifier = Modifier.fillMaxSize().background(Color(0xAA000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(STONE_RAISED).border(2.dp, GOLD_DIM)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(16.dp),
        ) {
            KText(slotLabel(slot).uppercase(), textStyle = TextStyle(color = GOLD, fontSize = 16.sp))
            Spacer(Modifier.height(10.dp))
            if (eligible.isEmpty() && equipped == null) {
                KText("Nothing in your bag fits here.", textStyle = TextStyle(color = STEEL, fontSize = 14.sp))
            }
            Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                eligible.forEach { item -> PickerItemRow(item, catalog.itemDef(item.def), count = pool.count { it == item }) { onPick(item) } }
            }
            if (equipped != null) {
                GoldButton("Unequip ${instanceLabel(equipped, catalog)}", modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { onPick(null) }
            }
            GoldButton("Cancel", modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}

/**
 * Whether [def] may go in [slot]. An explicit `validSlots` is authoritative; an item with none is
 * "unconstrained gear" (docs/20), but a pure consumable (potion — has `useEffects`, no slots) is not
 * equipment at all and must not clutter every slot's list.
 */
internal fun itemFitsSlot(def: de.jackbeback.pocketquest.core.model.ItemDef, slot: Slot): Boolean =
    if (def.validSlots.isNotEmpty()) slot in def.validSlots else def.useEffects.isEmpty()

/** One bag item in the slot sheet: icon, name (with count and a two-handed note), and what it does. */
@Composable
private fun PickerItemRow(instance: ItemInstance, def: de.jackbeback.pocketquest.core.model.ItemDef, count: Int, onClick: () -> Unit) {
    val icon by produceState<ImageBitmap?>(null, def.icon) {
        value = def.icon?.let { GameAssetManifest.load().prop(it) }?.let { GameSpriteLoader.load(it.file) }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).background(STONE).border(2.dp, GOLD_DIM)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(STONE_RAISED).border(1.dp, STEEL), contentAlignment = Alignment.Center) {
            icon?.let { Image(it, null, filterQuality = FilterQuality.None, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            KText(def.name + (if (instance.upgradeCount > 0) " +${instance.upgradeCount}" else "") + (if (count > 1) " ×$count" else "") + (if (def.twoHanded) " (two-handed)" else ""), textStyle = TextStyle(color = PARCHMENT, fontSize = 15.sp))
            val effect = describeModifiers(def.modifiers)
            if (effect.isNotBlank()) KText(effect, textStyle = TextStyle(color = STEEL, fontSize = 12.sp))
        }
    }
}

/** Dark-theme counterpart of `InkButton` (which is ink on paper and unreadable here). */
@Composable
internal fun GoldButton(label: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(if (selected) GOLD_DIM else STONE)
            .border(2.dp, if (selected) GOLD else GOLD_DIM)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        KText(label, textStyle = TextStyle(color = PARCHMENT, fontSize = 14.sp, textAlign = TextAlign.Center))
    }
}

private fun describeRejection(reasons: List<EquipmentTransactionRejection>): String =
    reasons.joinToString("; ") { reason ->
        when (reason) {
            is EquipmentTransactionRejection.CarryCapacityExceeded -> "Bag full (${reason.current}/${reason.capacity})"
            is EquipmentTransactionRejection.SlotRejected -> reason.reasons.joinToString(", ") { describeEquipRejection(it) }
        }
    }

private fun describeEquipRejection(reason: EquipRejection): String = when (reason) {
    EquipRejection.AttunementLimitReached -> "attunement limit reached (3 items)"
    EquipRejection.TwoHandedRequiresMainHand -> "two-handed items must go in Main Hand"
    is EquipRejection.OffHandMustBeEmptyForTwoHanded -> "Off Hand must be empty for a two-handed weapon"
    is EquipRejection.MainHandHoldsTwoHanded -> "Main Hand holds a two-handed weapon"
    is EquipRejection.SlotNotValidForItem -> "that item can't go in this slot"
}
