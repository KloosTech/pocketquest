package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.ShopPool
import de.jackbeback.pocketquest.core.model.TriggerContent
import de.jackbeback.pocketquest.core.run.BuyResult
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.SellResult
import de.jackbeback.pocketquest.core.run.buy
import de.jackbeback.pocketquest.core.run.offerShopVisit
import de.jackbeback.pocketquest.core.run.resolveShopNode
import de.jackbeback.pocketquest.core.run.sell
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER

private const val SHOP_ITEMS_PER_VISIT = 4

/**
 * docs/13-encounters-and-events.md's Shops section — offered stock is picked once per visit
 * (`remember(run.partyPos)`), buy/sell mutate a local working [RunState] as the player shops, and
 * only "Leave Shop" hands the final state back to be persisted and marked visited.
 */
@Composable
fun ShopNodeScreen(run: RunState, cat: Catalog, content: TriggerContent.Shop, pools: List<ShopPool>, onDone: (RunState) -> Unit) {
    val (shop, rngAfterShopPick) = remember(run.partyPos) { resolveShopNode(run, content, pools, cat) }
    val (rngAfterOffer, offered) = remember(run.partyPos) { offerShopVisit(shop, SHOP_ITEMS_PER_VISIT, rngAfterShopPick) }
    var working by remember(run.partyPos) { mutableStateOf(run.copy(rng = rngAfterOffer)) }
    var message by remember(run.partyPos) { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(PAPER).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            KText("Shop", textStyle = TextStyle(color = INK, fontSize = 28.sp), modifier = Modifier.weight(1f))
            KText("Gold: ${working.gold}", textStyle = TextStyle(color = INK, fontSize = 16.sp))
        }
        Spacer(modifier = Modifier.size(16.dp))

        // Stock and inventory scroll; Leave Shop stays pinned at the bottom edge.
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            offered.forEach { entry ->
                ShopRow("${cat.itemDef(entry.item).name}", "${entry.price}g", "Buy") {
                    when (val result = buy(working, entry, cat)) {
                        is BuyResult.Bought -> { working = result.run; message = null }
                        is BuyResult.Rejected -> message = result.reasons.joinToString(", ") { it.toString() }
                    }
                }
            }

            Spacer(modifier = Modifier.size(24.dp))
            KText("Inventory", textStyle = TextStyle(color = INK, fontSize = 18.sp))
            Spacer(modifier = Modifier.size(8.dp))
            if (working.inventory.items.isEmpty()) {
                KText("Nothing to sell.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            }
            working.inventory.items.distinct().forEach { item ->
                val count = working.inventory.items.count { it == item }
                ShopRow(cat.itemDef(item).name + if (count > 1) " ×$count" else "", null, "Sell") {
                    when (val result = sell(working, item, cat)) {
                        is SellResult.Sold -> { working = result.run; message = null }
                        is SellResult.Rejected -> message = result.reasons.joinToString(", ") { it.toString() }
                    }
                }
            }

            message?.let {
                Spacer(modifier = Modifier.size(8.dp))
                KText(it, textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
        }

        Spacer(modifier = Modifier.size(12.dp))
        InkButton("Leave Shop", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = { onDone(working) })
    }
}

/** One shop line: name left, optional price and the action button right-aligned so every row's button lines up. */
@Composable
private fun ShopRow(name: String, price: String?, action: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        KText(name, textStyle = TextStyle(color = INK, fontSize = 16.sp), modifier = Modifier.weight(1f))
        if (price != null) KText(price, textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp), modifier = Modifier.padding(end = 12.dp))
        InkButton(action, modifier = Modifier.width(88.dp), onClick = onClick)
    }
}
