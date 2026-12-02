package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.run.PartyMember
import de.jackbeback.pocketquest.core.run.RunState
import de.jackbeback.pocketquest.core.run.applyRest
import de.jackbeback.pocketquest.core.run.toEntity
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.PAPER
import tech.kloos.kompound.text.KText

/**
 * A Rest tile's screen: the camp scene (framed), what the camp will do per party member (HP before →
 * after, from the same [applyRest] the Continue button commits — no second implementation of the
 * heal rule), and Continue pinned to the bottom edge where a thumb reaches. The heal itself is
 * applied by the caller on [onContinue]; nothing here mutates state.
 */
@Composable
fun RestNodeScreen(run: RunState, cat: Catalog, onContinue: () -> Unit) {
    val healed = applyRest(run, cat).party.associateBy { it.memberId }
    Column(modifier = Modifier.fillMaxSize().background(PAPER).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        // Content sits in the vertical middle of the free space; the min-height trick keeps it
        // scrollable (instead of clipped) on a short screen or with a big party.
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            KText("Rest", textStyle = TextStyle(color = INK, fontSize = 32.sp))
            Spacer(Modifier.height(4.dp))
            KText("The party makes camp and recovers.", textStyle = TextStyle(color = INK_FAINT, fontSize = 14.sp))
            Spacer(Modifier.height(20.dp))
            CampScene(run.party.map { campFigureFor(it, cat) })
            Spacer(Modifier.height(24.dp))
            run.party.forEach { member ->
                RestMemberRow(member, healed.getValue(member.memberId), cat)
                Spacer(Modifier.height(16.dp))
            }
        }
        }
        Spacer(Modifier.height(12.dp))
        InkButton("Continue", modifier = Modifier.fillMaxWidth(), emphasized = true, onClick = onContinue)
    }
}

/** The four figures the camp art ships with, drawn back-to-front in this order. */
private enum class CampFigure(val file: String, val spriteIds: Set<String>) {
    Priest("rest/priest.png", setOf("priest")),
    Knight("rest/knight.png", setOf("knight")),
    Rogue("rest/rogue.png", setOf("rogue")),
    Wizard("rest/wizard.png", setOf("wizard")),
}

/**
 * Which camp figure sits for [member]: the one whose id matches the archetype's `spriteId` (the
 * art is keyed the way the sprite is, so a new Priest archetype with `spriteId = "priest"` shows up
 * with no code change). Null when the archetype has no figure of its own — [CampScene] seats those
 * members in whichever seats are still empty so a camp never looks abandoned.
 */
private fun campFigureFor(member: PartyMember, cat: Catalog): CampFigure? {
    val spriteId = cat.archetype(member.archetype).spriteId
    return CampFigure.entries.firstOrNull { spriteId in it.spriteIds }
}

private const val CAMP_ASPECT = 1376f / 768f

/**
 * The empty campsite with one cut-out overlay per seated figure on top (all overlays share the
 * scene's 1376x768 canvas, so stacking them needs no positioning), inside an ink double-rule frame
 * with corner studs. Drawn with nearest-neighbour filtering — it is pixel art. Figures fade in one
 * after another so the camp feels like it fills up.
 */
@Composable
private fun CampScene(figures: List<CampFigure?>) {
    val seated = remember(figures) {
        val matched = figures.filterNotNull().distinct()
        val spare = CampFigure.entries.filter { it !in matched }.iterator()
        // Members without a figure of their own take any seat nobody claimed.
        val extras = figures.count { it == null }.let { n -> List(n) { if (spare.hasNext()) spare.next() else null }.filterNotNull() }
        (matched + extras).sortedBy { it.ordinal }
    }
    val scene by produceState<ImageBitmap?>(null) { value = GameSpriteLoader.loadScene("rest/camp.jpg") }
    val overlays by produceState<Map<CampFigure, ImageBitmap>>(emptyMap(), seated) {
        value = seated.mapNotNull { f -> GameSpriteLoader.loadScene(f.file)?.let { f to it } }.toMap()
    }

    // Outer padding leaves room for the corner studs, which are drawn outside the frame proper.
    Box(
        modifier = Modifier.fillMaxWidth().padding(6.dp).drawBehind {
            val stud = 12.dp.toPx()
            val inset = -3.dp.toPx()
            listOf(
                Offset(inset, inset), Offset(size.width - stud - inset, inset),
                Offset(inset, size.height - stud - inset), Offset(size.width - stud - inset, size.height - stud - inset),
            ).forEach { drawRect(INK, topLeft = it, size = Size(stud, stud)) }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(3.dp, INK)
                .padding(5.dp)
                .border(1.dp, INK)
                .background(INK)
                .aspectRatio(CAMP_ASPECT),
        ) {
            val base = scene
            if (base != null) {
                Image(base, contentDescription = "Camp", filterQuality = FilterQuality.None, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            }
            seated.forEachIndexed { index, figure ->
                val bitmap = overlays[figure] ?: return@forEachIndexed
                val alpha by animateFloatAsState(1f, tween(durationMillis = 600, delayMillis = 200 + index * 250), label = "camp-${figure.name}")
                Image(
                    bitmap, contentDescription = figure.name, filterQuality = FilterQuality.None,
                    contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize().alpha(alpha),
                )
            }
        }
    }
}

@Composable
private fun RestMemberRow(before: PartyMember, after: PartyMember, cat: Catalog) {
    val maxHp = before.toEntity(cat).stats(cat).maxHp
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            KText(before.name, textStyle = TextStyle(color = INK, fontSize = 16.sp))
            KText(if (before.hp == after.hp) "${before.hp} / $maxHp HP" else "${before.hp} → ${after.hp} / $maxHp HP", textStyle = TextStyle(color = INK, fontSize = 14.sp))
        }
        Spacer(Modifier.height(6.dp))
        // Bar: faint = current HP, solid = HP after rest, both over the empty track.
        Box(modifier = Modifier.fillMaxWidth().height(10.dp).background(INK_FAINT.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(after.hp.toFloat() / maxHp).background(INK.copy(alpha = 0.55f)))
            Box(Modifier.fillMaxHeight().fillMaxWidth(before.hp.toFloat() / maxHp).background(INK))
        }
    }
}
