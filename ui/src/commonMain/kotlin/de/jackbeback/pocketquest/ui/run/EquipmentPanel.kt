package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Equipment
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import tech.kloos.kompound.text.KText

// The equipment screen is deliberately dark stone + gold, like its reference art, rather than the
// paper/ink of the rest of the app: it reads as "a character sheet you look at", and the dark panel
// lets item icons and the character sprite carry the colour.
internal val STONE = Color(0xFF14161B)
internal val STONE_RAISED = Color(0xFF1F232B)
internal val STEEL = Color(0xFF7D8694)
internal val GOLD = Color(0xFFC9A24B)
internal val GOLD_DIM = Color(0xFF7A6430)
internal val PARCHMENT = Color(0xFFE6D9B5)

/** What the panel's centre stat strip shows — plain numbers, derived by the caller from `stats()` (nothing is stored). */
data class EquipmentStats(val hp: Int, val maxHp: Int, val mana: Int, val maxMana: Int, val armorClass: Int, val speed: Int)

/**
 * Paper-doll layout, portrait-friendly: armour down the left, accessories down the right, the
 * character on a plinth in the middle, the two hands plus the stat strip along the bottom.
 * Stateless — the caller owns the data and decides what a tap does ([onSlotClick]); [selectedSlot]
 * only drives the highlight. Each slot carries a `slot <Name> <item|empty>` accessibility label so
 * UI tests can address it.
 */
@Composable
fun EquipmentPanel(
    equipment: Equipment,
    catalog: Catalog,
    characterSprite: ImageBitmap?,
    stats: EquipmentStats,
    selectedSlot: Slot?,
    onSlotClick: (Slot) -> Unit,
    modifier: Modifier = Modifier,
    /** docs/65 selection mode: non-null dims every slot outside the set (Forge/Teacher show what they can work on). */
    highlight: Set<Slot>? = null,
) {
    val left = listOf(Slot.Helm, Slot.Armor, Slot.Gloves, Slot.Legs, Slot.Boots)
    val right = listOf(Slot.Amulet, Slot.Cloak, Slot.Ring1, Slot.Ring2)
    val gap = 8.dp
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Character view is 2.5 slots wide; whatever width we are given is split on that ratio.
        val slotSize = (maxWidth - gap * 2) / 4.5f
        val columnHeight = slotSize * left.size + gap * (left.size - 1)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                SlotColumn(left, equipment, catalog, slotSize, gap, selectedSlot, highlight, onSlotClick)
                CharacterView(characterSprite, Modifier.size(width = slotSize * 2.5f, height = columnHeight))
                SlotColumn(right, equipment, catalog, slotSize, gap, selectedSlot, highlight, onSlotClick)
            }
            Spacer(Modifier.height(gap))
            Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                EquipmentSlotCell(Slot.MainHand, equipment, catalog, slotSize, selectedSlot == Slot.MainHand, highlight, onSlotClick)
                StatStrip(stats, Modifier.size(width = slotSize * 2.5f, height = slotSize))
                EquipmentSlotCell(Slot.OffHand, equipment, catalog, slotSize, selectedSlot == Slot.OffHand, highlight, onSlotClick)
            }
        }
    }
}

@Composable
private fun SlotColumn(
    slots: List<Slot>, equipment: Equipment, catalog: Catalog, slotSize: androidx.compose.ui.unit.Dp,
    gap: androidx.compose.ui.unit.Dp, selected: Slot?, highlight: Set<Slot>?, onClick: (Slot) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        slots.forEach { EquipmentSlotCell(it, equipment, catalog, slotSize, selected == it, highlight, onClick) }
    }
}

/** One square slot: steel frame, gold corner brackets, the item's icon (or its name when it has none), or the faint slot name when empty. */
@Composable
private fun EquipmentSlotCell(slot: Slot, equipment: Equipment, catalog: Catalog, size: androidx.compose.ui.unit.Dp, selected: Boolean, highlight: Set<Slot>?, onClick: (Slot) -> Unit) {
    val item = equipment.slots[slot]
    val upgrades = item?.upgradeCount ?: 0
    val def = item?.let { catalog.items[it.def] }
    val icon by produceState<ImageBitmap?>(null, def?.icon) {
        val id = def?.icon
        value = id?.let { GameAssetManifest.load().prop(it) }?.let { GameSpriteLoader.load(it.file) }
    }
    Box(
        modifier = Modifier
            .size(size)
            .background(STONE_RAISED)
            .border(2.dp, if (selected || highlight?.contains(slot) == true) GOLD else STEEL)
            .drawBehind { cornerBrackets(if (selected || highlight?.contains(slot) == true) GOLD else GOLD_DIM) }
            .alpha(if (highlight != null && slot !in highlight) 0.4f else 1f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick(slot) }
            .semantics { contentDescription = "slot ${slot.name} ${def?.name ?: "empty"}${if (upgrades > 0) " +$upgrades" else ""}" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            icon != null -> Image(icon!!, null, filterQuality = FilterQuality.None, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            def != null -> KText(def.name, textStyle = TextStyle(color = PARCHMENT, fontSize = 11.sp, textAlign = TextAlign.Center), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
            else -> KText(slotLabel(slot), textStyle = TextStyle(color = STEEL.copy(alpha = 0.6f), fontSize = 11.sp, textAlign = TextAlign.Center))
        }
        // docs/65: upgrade pips — a small gold badge so investment is visible at a glance.
        if (upgrades > 0) {
            KText("+$upgrades", textStyle = TextStyle(color = GOLD, fontSize = 11.sp), modifier = Modifier.align(Alignment.BottomEnd).background(STONE).padding(horizontal = 3.dp))
        }
    }
}

/** Gold L-shaped brackets at the four corners, as in the reference. */
private fun DrawScope.cornerBrackets(color: Color) {
    val len = 9.dp.toPx()
    val w = 2.5.dp.toPx()
    fun l(a: Offset, b: Offset) = drawLine(color, a, b, strokeWidth = w)
    l(Offset(0f, 0f), Offset(len, 0f)); l(Offset(0f, 0f), Offset(0f, len))
    l(Offset(size.width, 0f), Offset(size.width - len, 0f)); l(Offset(size.width, 0f), Offset(size.width, len))
    l(Offset(0f, size.height), Offset(len, size.height)); l(Offset(0f, size.height), Offset(0f, size.height - len))
    l(Offset(size.width, size.height), Offset(size.width - len, size.height)); l(Offset(size.width, size.height), Offset(size.width, size.height - len))
}

@Composable
private fun CharacterView(sprite: ImageBitmap?, modifier: Modifier) {
    Box(modifier = modifier.background(STONE).border(2.dp, GOLD_DIM).drawBehind { cornerBrackets(GOLD) }, contentAlignment = Alignment.BottomCenter) {
        // The plinth the character stands on.
        Box(Modifier.fillMaxWidth(0.7f).height(18.dp).padding(bottom = 6.dp).background(Color(0xFF2C313B)))
        if (sprite != null) {
            Image(sprite, "Character", filterQuality = FilterQuality.None, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 18.dp))
        }
        KText("Character", textStyle = TextStyle(color = PARCHMENT, fontSize = 11.sp), modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
    }
}

@Composable
private fun StatStrip(stats: EquipmentStats, modifier: Modifier) {
    Box(modifier = modifier.background(STONE).border(2.dp, GOLD_DIM).padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth()) { Stat("HP", "${stats.hp}/${stats.maxHp}", Color(0xFFE05A5A), Modifier.weight(1f)); Stat("AC", "${stats.armorClass}", PARCHMENT, Modifier.weight(1f)) }
            Row(Modifier.fillMaxWidth()) { Stat("MP", "${stats.mana}/${stats.maxMana}", Color(0xFF6AA9E8), Modifier.weight(1f)); Stat("SPD", "${stats.speed}", PARCHMENT, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, labelColor: Color, modifier: Modifier) {
    Row(modifier = modifier.semantics { contentDescription = "stat $label $value" }, verticalAlignment = Alignment.CenterVertically) {
        KText(label, textStyle = TextStyle(color = labelColor, fontSize = 11.sp), modifier = Modifier.padding(end = 4.dp))
        KText(value, textStyle = TextStyle(color = PARCHMENT, fontSize = 12.sp))
    }
}

internal fun slotLabel(slot: Slot): String = when (slot) {
    Slot.MainHand -> "Main hand"
    Slot.OffHand -> "Off hand"
    Slot.Armor -> "Armor"
    Slot.Helm -> "Helm"
    Slot.Ring1, Slot.Ring2 -> "Ring"
    Slot.Amulet -> "Amulet"
    Slot.Cloak -> "Cloak"
    Slot.Gloves -> "Gloves"
    Slot.Legs -> "Legs"
    Slot.Boots -> "Boots"
}
