package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.ui.assets.GameAssetManifest
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

/** The archetype's own sprite (`Archetype.spriteId`), or null while it loads / when it has none — never a crash, same contract as every other sprite lookup. */
@Composable
fun rememberArchetypeSprite(catalog: Catalog, archetype: ArchetypeId): ImageBitmap? {
    val sprite by produceState<ImageBitmap?>(null, archetype) {
        val spriteId = catalog.archetypes[archetype]?.spriteId
        value = spriteId?.let { GameAssetManifest.load().prop(it) }?.let { GameSpriteLoader.load(it.file) }
    }
    return sprite
}

/** A square ink-framed portrait of [archetype]'s sprite — used wherever a champion needs a face (creation, party picker). */
@Composable
fun ArchetypePortrait(catalog: Catalog, archetype: ArchetypeId, size: Dp, modifier: Modifier = Modifier) {
    val sprite = rememberArchetypeSprite(catalog, archetype)
    Box(modifier = modifier.size(size).background(PAPER_SHEET).border(1.5.dp, INK), contentAlignment = Alignment.BottomCenter) {
        if (sprite != null) Image(sprite, null, filterQuality = FilterQuality.None, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}
