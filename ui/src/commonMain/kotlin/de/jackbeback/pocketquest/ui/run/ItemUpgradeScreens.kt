package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.ItemInstance
import de.jackbeback.pocketquest.core.model.Slot
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.model.effectiveModifiers
import de.jackbeback.pocketquest.core.model.grantedActionIds
import de.jackbeback.pocketquest.core.run.ForgeOffer
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.UpgradeOption
import de.jackbeback.pocketquest.core.run.UpgradeRejection
import de.jackbeback.pocketquest.core.run.UpgradeResult
import de.jackbeback.pocketquest.core.run.afterForge
import de.jackbeback.pocketquest.core.run.afterLesson
import de.jackbeback.pocketquest.core.run.applyForgeOffer
import de.jackbeback.pocketquest.core.run.applyLesson
import de.jackbeback.pocketquest.core.run.canEnchant
import de.jackbeback.pocketquest.core.run.candidateAffixes
import de.jackbeback.pocketquest.core.run.effectiveAction
import de.jackbeback.pocketquest.core.run.forgeOffers
import de.jackbeback.pocketquest.core.run.lessonOffers
import de.jackbeback.pocketquest.core.run.teachableActions
import de.jackbeback.pocketquest.ui.describeEffects
import de.jackbeback.pocketquest.ui.describeModifiers
import tech.kloos.kompound.text.KText

/**
 * docs/65-item-and-action-upgrades.md's Forge: pick an equipped item on the Equipment panel (upgradable
 * slots are lit, the rest dimmed), then choose one of its offers — each shows before → after and its price.
 * [onDone] gets the run and whether anything was bought, so the caller can retire the tile.
 */
@Composable
fun ForgeNodeScreen(run: RunState, cat: Catalog, content: TriggerContent.Forge, onDone: (RunState, Boolean) -> Unit) {
    UpgradeShell(
        run = run, cat = cat, title = content.title, scene = content.scene, flavor = content.flavor.ifBlank { "Pick a piece of gear to improve." },
        canUpgrade = { slot, item -> canEnchant(item, content, cat) || candidateAffixes(slot, item, content, cat).isNotEmpty() },
        onDone = onDone,
    ) { working, member, slot, item, commit ->
        val offered = remember(member.memberId, slot, item) { forgeOffers(slot, item, content, cat, working.rng) }
        offered.second.forEach { offer ->
            val after = item.afterForge(offer)
            OfferCard(
                title = when (offer) {
                    is ForgeOffer.Enchant -> "Enchant to +${offer.toLevel}"
                    is ForgeOffer.Affix -> offer.def.name
                },
                body = buildList {
                    if (offer is ForgeOffer.Affix && offer.def.description.isNotBlank()) add(offer.def.description)
                    addAll(itemChangeLines(item, after, cat))
                },
                price = offer.cost,
                verb = "Forge",
            ) {
                commit(applyForgeOffer(working, member.memberId, slot, offer)) { it.copy(rng = offered.first) }
            }
        }
        if (offered.second.isEmpty()) KText("Nothing more can be done to this item here.", textStyle = TextStyle(color = STEEL, fontSize = 13.sp))
    }
}

/** Stat and action differences between two states of the same item, as short before → after lines. */
private fun itemChangeLines(before: ItemInstance, after: ItemInstance, cat: Catalog): List<String> = buildList {
    val statsBefore = describeModifiers(before.effectiveModifiers(cat))
    val statsAfter = describeModifiers(after.effectiveModifiers(cat))
    if (statsBefore != statsAfter) add("${statsBefore.ifBlank { "No bonuses" }} → ${statsAfter.ifBlank { "No bonuses" }}")
    for (base in after.grantedActionIds(cat)) {
        if (base !in before.grantedActionIds(cat)) {
            add("Grants ${cat.actionDef(base).name}")
            continue
        }
        val was = describeEffects(before.effectiveAction(base, cat).effects, cat)
        val now = describeEffects(after.effectiveAction(base, cat).effects, cat)
        if (was != now) add("${cat.actionDef(base).name}: $was → $now")
    }
}

/**
 * docs/65's Teacher: same shell, but the offers are lessons for one action the item grants — either an
 * enhancement or a replacement by an authored variant.
 */
@Composable
fun TeacherNodeScreen(run: RunState, cat: Catalog, content: TriggerContent.Upgrade, onDone: (RunState, Boolean) -> Unit) {
    UpgradeShell(
        run = run, cat = cat, title = content.title, scene = content.scene, flavor = content.flavor.ifBlank { "Choose an item, then a technique to teach it." },
        canUpgrade = { _, item -> teachableActions(item, content, cat).isNotEmpty() },
        onDone = onDone,
    ) { working, member, slot, item, commit ->
        var base by remember(member.memberId, slot, item) { mutableStateOf<ActionId?>(null) }
        val chosen = base
        if (chosen == null) {
            KText("Which technique?", textStyle = TextStyle(color = PARCHMENT, fontSize = 14.sp))
            Spacer(Modifier.height(6.dp))
            teachableActions(item, content, cat).forEach { id ->
                GoldButton(cat.actionDef(id).name, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) { base = id }
            }
        } else {
            val offered = remember(member.memberId, slot, item, chosen) { lessonOffers(chosen, item, content, cat, working.rng) }
            offered.second.forEach { option: UpgradeOption ->
                val after = item.afterLesson(chosen, option)
                val was = item.effectiveAction(chosen, cat)
                val now = after.effectiveAction(chosen, cat)
                OfferCard(
                    title = if (option.replaceWith != null) "${option.name} (replaces ${cat.actionDef(chosen).name})" else option.name,
                    body = buildList {
                        if (option.description.isNotBlank()) add(option.description)
                        add("Now: ${was.name} · ${was.cost.apCost} AP · ${describeEffects(was.effects, cat)}")
                        add("After: ${now.name} · ${now.cost.apCost} AP · ${describeEffects(now.effects, cat)}")
                    },
                    price = content.lessonCost,
                    verb = "Learn",
                ) {
                    commit(applyLesson(working, member.memberId, slot, chosen, option, content)) { it.copy(rng = offered.first) }
                }
            }
            if (offered.second.isEmpty()) KText("Nothing left to teach for this technique.", textStyle = TextStyle(color = STEEL, fontSize = 13.sp))
            Spacer(Modifier.height(6.dp))
            GoldButton("Other technique", modifier = Modifier.fillMaxWidth()) { base = null }
        }
    }
}

/**
 * Shared frame: gold readout, character tabs, the Equipment panel in selection mode, and the offers for the
 * tapped item supplied by [offers]. `commit` applies an [UpgradeResult], showing a rejection reason in place
 * (never silently) or finishing the visit with the updated run.
 */
@Composable
private fun UpgradeShell(
    run: RunState,
    cat: Catalog,
    title: String,
    scene: String,
    flavor: String,
    canUpgrade: (Slot, ItemInstance) -> Boolean,
    onDone: (RunState, Boolean) -> Unit,
    offers: @Composable (
        working: RunState, member: PartyMember, slot: Slot, item: ItemInstance,
        commit: (UpgradeResult, (RunState) -> RunState) -> Unit,
    ) -> Unit,
) {
    var memberId by remember(run.partyPos) { mutableStateOf(run.party.first().memberId) }
    var slot by remember(run.partyPos) { mutableStateOf<Slot?>(null) }
    var message by remember(run.partyPos) { mutableStateOf<String?>(null) }
    val member = run.party.first { it.memberId == memberId }
    val lit = member.equipment.slots.filter { (s, item) -> canUpgrade(s, item) }.keys
    val sprite = rememberArchetypeSprite(cat, member.archetype)
    val picked = slot?.let { s -> member.equipment.slots[s]?.let { s to it } }

    Column(modifier = Modifier.fillMaxSize().background(STONE).padding(horizontal = 12.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KText(title.uppercase(), textStyle = TextStyle(color = GOLD, fontSize = 24.sp), modifier = Modifier.weight(1f))
            KText("Gold: ${run.gold}", textStyle = TextStyle(color = PARCHMENT, fontSize = 14.sp))
        }
        KText(flavor, textStyle = TextStyle(color = STEEL, fontSize = 13.sp), modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Ambience for the pick step only; once an item is chosen the offers need the room.
            if (picked == null) {
                SceneFrame("upgrade/$scene.jpg", title, GOLD_DIM)
                Spacer(Modifier.height(8.dp))
            }
            if (run.party.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    run.party.forEach { GoldButton(it.name, selected = it.memberId == memberId) { memberId = it.memberId; slot = null; message = null } }
                }
                Spacer(Modifier.height(10.dp))
            }
            EquipmentPanel(
                member.equipment, cat, sprite, member.toEquipmentStats(cat), slot,
                onSlotClick = { s ->
                    message = null
                    if (s in lit) slot = s else message = if (member.equipment.slots[s] == null) "Nothing equipped there." else "Nothing more to do with that item here."
                },
                highlight = lit,
            )
            message?.let { KText(it, textStyle = TextStyle(color = Color(0xFFE05A5A), fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            if (picked == null) {
                KText(if (lit.isEmpty()) "None of this party's equipment can be improved here." else "Tap a lit slot.", textStyle = TextStyle(color = STEEL, fontSize = 13.sp))
            } else {
                KText(instanceLabel(picked.second, cat).uppercase(), textStyle = TextStyle(color = GOLD, fontSize = 15.sp), modifier = Modifier.padding(bottom = 6.dp))
                offers(run, member, picked.first, picked.second) { result, fix ->
                    when (result) {
                        is UpgradeResult.Applied -> onDone(fix(result.run), true)
                        is UpgradeResult.Rejected -> message = result.reasons.joinToString("; ") { describeUpgradeRejection(it) }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        GoldButton("Leave", modifier = Modifier.fillMaxWidth()) { onDone(run, false) }
    }
}

/** One option: title, before → after lines, the price and the button that commits it. A too-poor click is rejected by the core and shown above, not hidden. */
@Composable
private fun OfferCard(title: String, body: List<String>, price: Int, verb: String, onConfirm: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).background(STONE_RAISED).border(2.dp, GOLD_DIM).padding(12.dp)) {
        KText(title, textStyle = TextStyle(color = PARCHMENT, fontSize = 15.sp))
        body.forEach { KText(it, textStyle = TextStyle(color = STEEL, fontSize = 12.sp), modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(8.dp))
        GoldButton(
            if (price > 0) "$verb — ${price}g" else verb,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "offer $title" },
            onClick = onConfirm,
        )
    }
}

private fun describeUpgradeRejection(reason: UpgradeRejection): String = when (reason) {
    is UpgradeRejection.NotEnoughGold -> "Not enough gold (need ${reason.need}, have ${reason.have})"
    is UpgradeRejection.NothingEquipped -> "Nothing is equipped there"
    is UpgradeRejection.AtCap -> "Already at the limit for ${reason.what}"
}
