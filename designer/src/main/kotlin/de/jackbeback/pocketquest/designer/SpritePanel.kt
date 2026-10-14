package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale

/**
 * docs/Knight-rework: one place to browse EVERY imported sprite regardless of kind — every other
 * picker in this app (PropPicker, StatusIconPicker, ArchetypePanel's character-sprite select,
 * ActionPanel's projectile-sprite select, ItemIconPicker) only ever shows its own [kind] slice with
 * no search/tag filtering. [AssetManifest.allSprites]/[AssetManifest.allTags] back the browse list
 * here; [ManifestAsset.tags] is a general-purpose tag set independent of `PropDef.tags` (which stays
 * scoped to prop-placement filtering — see [ManifestAsset]'s own doc comment for why they're separate).
 *
 * The default-rotation editor is the other half of this tab's ask: [ManifestAsset.defaultRotationDegrees]
 * corrects for art that wasn't drawn pointing right/east, the direction `ui.Director.kt`'s projectile
 * launch assumes for every sprite. Shown for every sprite (not gated to `kind == "projectile"`) since
 * nothing here can know in advance which sprite ends up used as one.
 */
@Composable
fun SpritePanel(modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var activeTags by remember { mutableStateOf(setOf<String>()) }
    var kindFilter by remember { mutableStateOf<String?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var importKind by remember { mutableStateOf("prop") }

    val all = AssetManifest.allSprites
    val filtered = remember(all, query, activeTags, kindFilter) {
        all.filter { asset ->
            (kindFilter == null || asset.kind == kindFilter) &&
                (query.isBlank() || asset.id.contains(query, ignoreCase = true) || asset.file.contains(query, ignoreCase = true)) &&
                (activeTags.isEmpty() || asset.tags.any { it in activeTags })
        }.sortedBy { it.id }
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(300.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("SPRITES (${all.size} imported)")
            InkTextField(query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))

            InkLabel("KIND", modifier = Modifier.padding(top = 8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                InkButton("All", modifier = Modifier.padding(end = 4.dp), emphasized = kindFilter == null, onClick = { kindFilter = null })
                AssetManifest.allKinds.forEach { kind ->
                    InkButton(kind, modifier = Modifier.padding(end = 4.dp), emphasized = kindFilter == kind, onClick = { kindFilter = if (kindFilter == kind) null else kind })
                }
            }

            val allTags = AssetManifest.allTags
            if (allTags.isNotEmpty()) {
                InkLabel("TAGS", modifier = Modifier.padding(top = 8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    allTags.forEach { tag ->
                        InkButton(
                            tag,
                            modifier = Modifier.padding(end = 4.dp),
                            emphasized = tag in activeTags,
                            onClick = { activeTags = if (tag in activeTags) activeTags - tag else activeTags + tag },
                        )
                    }
                }
            }

            LazyColumn(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                items(filtered) { asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = asset.id }
                            .background(if (asset.id == selectedId) PAPER else PAPER_SHEET)
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val bmp = remember(asset.file) { SpriteLoader.load(PROPS_DIR + asset.file) }
                        if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            KText(asset.id, textStyle = TextStyle(color = INK, fontSize = 13.sp))
                            KText(asset.kind, textStyle = TextStyle(color = INK_FAINT, fontSize = 10.sp))
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item { KText("No sprites match.", textStyle = TextStyle(color = INK_FAINT, fontSize = 12.sp), modifier = Modifier.padding(8.dp)) }
                }
            }

            InkLabel("IMPORT NEW SPRITE", modifier = Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                InkLabel("kind", modifier = Modifier.padding(end = 4.dp))
                InkTextField(importKind, onValueChange = { importKind = it }, modifier = Modifier.width(90.dp))
            }
            // docs/53: a "prop" kind imported here gets no footprint inference (tilesW/tilesH stay
            // null, same as every other kind) — the Props tab's own "+ Add Prop" button is still the
            // right place for a placeable prop, which needs that inference to render un-squished.
            InkButton(
                "+ Import…",
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                onClick = {
                    val source = chooseImageFile() ?: return@InkButton
                    val kind = importKind.trim().ifBlank { "prop" }
                    val imported = AssetManifest.importSprite(source, kind = kind) ?: return@InkButton
                    selectedId = imported.id
                },
            )
        }

        val selected = selectedId?.let { AssetManifest.prop(it) }
        if (selected != null) {
            SpriteEditor(selected)
        } else {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                KText("No sprite selected.", textStyle = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
        }
    }
}

private val ROTATION_PRESETS: List<Pair<String, Float>> = listOf("0°" to 0f, "90°" to 90f, "180°" to 180f, "270°" to 270f)
private const val ROTATION_NUDGE_DEGREES = 15f

@Composable
private fun SpriteEditor(asset: ManifestAsset) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        val bmp = remember(asset.file) { SpriteLoader.load(PROPS_DIR + asset.file) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (bmp != null) {
                Box(modifier = Modifier.size(72.dp).border(1.dp, INK_FAINT).background(PAPER), contentAlignment = Alignment.Center) {
                    Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(64.dp), contentScale = ContentScale.Fit)
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp)) {
                KText(asset.id, textStyle = TextStyle(color = INK, fontSize = 15.sp))
                KText(asset.file, textStyle = TextStyle(color = INK_FAINT, fontSize = 11.sp))
            }
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("KIND") }
        InkSelect(
            selected = asset.kind,
            options = (AssetManifest.allKinds + asset.kind).distinct().sorted(),
            label = { it },
            onSelect = { AssetManifest.updateKind(asset.id, it) },
        )

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("TAGS (comma-separated, filtering only — independent of PropDef.tags)") }
        var tagsText by remember(asset.id) { mutableStateOf(asset.tags.joinToString(", ")) }
        InkTextField(
            tagsText,
            onValueChange = { text ->
                tagsText = text
                AssetManifest.updateTags(asset.id, text.split(",").map { it.trim() }.filter { it.isNotEmpty() })
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Box(modifier = Modifier.padding(top = 16.dp)) {
            InkLabel("DEFAULT ROTATION — degrees to rotate this sprite's raw art so it visually points right/east, matching the projectile-launch rotation convention")
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            if (bmp != null) {
                RotationPreview(bmp, asset.defaultRotationDegrees)
            }
            Column(modifier = Modifier.padding(start = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ROTATION_PRESETS.forEach { (label, degrees) ->
                        InkButton(
                            label,
                            modifier = Modifier.padding(end = 4.dp),
                            emphasized = asset.defaultRotationDegrees == degrees,
                            onClick = { AssetManifest.updateDefaultRotation(asset.id, degrees) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    InkButton("-${ROTATION_NUDGE_DEGREES.toInt()}°", onClick = { AssetManifest.updateDefaultRotation(asset.id, asset.defaultRotationDegrees - ROTATION_NUDGE_DEGREES) })
                    FloatField(
                        asset.defaultRotationDegrees,
                        modifier = Modifier.width(64.dp).padding(horizontal = 4.dp),
                        onChange = { AssetManifest.updateDefaultRotation(asset.id, it) },
                    )
                    InkButton("+${ROTATION_NUDGE_DEGREES.toInt()}°", onClick = { AssetManifest.updateDefaultRotation(asset.id, asset.defaultRotationDegrees + ROTATION_NUDGE_DEGREES) })
                }
            }
        }
    }
}

/**
 * The sprite rotated by [degrees] alongside a fixed (never-rotating) "→" reference — dial [degrees]
 * until the sprite's own art lines up with that arrow, same idea as a compass rose. The arrow is
 * drawn OUTSIDE the rotated box specifically so it never moves — it's the target, not part of the
 * preview.
 */
@Composable
private fun RotationPreview(bitmap: ImageBitmap, degrees: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(96.dp).border(1.dp, INK_FAINT).background(PAPER), contentAlignment = Alignment.Center) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(72.dp).rotate(degrees),
                contentScale = ContentScale.Fit,
            )
        }
        Column(modifier = Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            KText("→", textStyle = TextStyle(color = INK, fontSize = 28.sp))
            KText("target", textStyle = TextStyle(color = INK_FAINT, fontSize = 10.sp))
        }
    }
}
