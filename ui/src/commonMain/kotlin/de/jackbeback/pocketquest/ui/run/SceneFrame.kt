package de.jackbeback.pocketquest.ui.run

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import de.jackbeback.pocketquest.ui.assets.GameSpriteLoader

/** The hand-authored scenes are all 1376x768. */
internal const val SCENE_ASPECT = 1376f / 768f

/**
 * A scene picture inside a double-rule frame with corner studs, drawn with nearest-neighbour filtering
 * (it is pixel art). Shared by the Rest camp and the Forge/Teacher screens; [overlays] draws on top of the
 * scene (the camp's figures) in the same 1376x768 canvas.
 */
@Composable
internal fun SceneFrame(scenePath: String, description: String, color: Color, modifier: Modifier = Modifier, overlays: @Composable BoxScope.() -> Unit = {}) {
    val scene by produceState<ImageBitmap?>(null, scenePath) { value = GameSpriteLoader.loadScene(scenePath) }
    // Outer padding leaves room for the corner studs, which are drawn outside the frame proper.
    Box(
        modifier = modifier.fillMaxWidth().padding(6.dp).drawBehind {
            val stud = 12.dp.toPx()
            val inset = -3.dp.toPx()
            listOf(
                Offset(inset, inset), Offset(size.width - stud - inset, inset),
                Offset(inset, size.height - stud - inset), Offset(size.width - stud - inset, size.height - stud - inset),
            ).forEach { drawRect(color, topLeft = it, size = Size(stud, stud)) }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(3.dp, color)
                .padding(5.dp)
                .border(1.dp, color)
                .background(color)
                .aspectRatio(SCENE_ASPECT),
        ) {
            scene?.let { Image(it, contentDescription = description, filterQuality = FilterQuality.None, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
            overlays()
        }
    }
}
