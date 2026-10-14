@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import tech.kloos.kompound.text.KText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.PropDef
import de.jackbeback.pocketquest.core.model.PropLayer
import de.jackbeback.pocketquest.core.model.PropPlacement
import de.jackbeback.pocketquest.core.model.SpawnRole
import de.jackbeback.pocketquest.core.model.TileType
import de.jackbeback.pocketquest.core.model.DecorationPlacement
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.InkTooltip
import de.jackbeback.pocketquest.ui.ink.PAPER
import kotlin.math.roundToInt


// docs/CLEANUP.md #2: split out of MapEditorPanel.kt — reusable prop/decoration/tool-swatch
// widgets. PropPicker/PropThumbnail/DecorationEditorPanel are already imported from other
// designer panels (StatusPanel.kt/ItemPanel.kt/OverworldMapPanel.kt) — this is their real home
// now, not a map-editor-specific file.

/** Mechanically accurate, straight off [TileType]'s fields (core/model/Grid.kt) — never invented copy. */
internal fun descriptionFor(tile: TileType): String = when (tile) {
    TileType.Wall -> "Wall (whole tile) — blocks movement and line of sight entirely, consumes the whole cell. For a thin room-divider that keeps floor on both sides, use the Wall tool instead."
    TileType.Difficult -> "Difficult terrain — walkable, costs 2 move points to enter instead of 1."
    TileType.InvisibleWall -> "Invisible wall — blocks movement only, never blocks line of sight, renders as plain floor to the player. For hand-placing collision under an off-grid decoration too big/oddly-shaped for a PropDef's own footprint to cover well. Shown here with a faint cross-hatch marker so you can find it again — that marker is authoring-only, never shown in :ui."
    else -> if (tile.hazard) {
        "Hazard — marked as dangerous ground. No on-enter effect is wired up in the engine yet; this only marks the tile for future content."
    } else {
        "Floor — walkable, normal move cost, doesn't block movement or sight."
    }
}

/** SpawnRole carries no mechanics beyond spawn-count matching against an EncounterSpec (doc16) — say so plainly, don't invent rules that don't exist. */
internal fun descriptionFor(role: SpawnRole?): String = when (role) {
    null -> "Erase — clears any spawn role from this tile."
    SpawnRole.Party -> "Party spawn — reserved for player characters at encounter start."
    SpawnRole.Enemy -> "Enemy spawn — reserved for regular enemy spawns."
    SpawnRole.Elite -> "Elite spawn — reserved for elite-tier enemy spawns."
    SpawnRole.Boss -> "Boss spawn — reserved for boss spawns."
    SpawnRole.Objective -> "Objective — reserved for a non-combatant objective tile. No engine-side rule is wired to this role yet beyond spawn-count matching."
    SpawnRole.LootCommon -> "Loot spawn (Common) — docs/37: reserved for a common-tier lootable container."
    SpawnRole.LootRare -> "Loot spawn (Rare) — docs/37: reserved for a rare-tier lootable container."
    SpawnRole.LootEpic -> "Loot spawn (Epic) — docs/37: reserved for an epic-tier lootable container."
    SpawnRole.LootLegendary -> "Loot spawn (Legendary) — docs/37: reserved for a legendary-tier lootable container."
}

internal const val WALL_DESCRIPTION =
    "Wall (edge) — click near a tile's border to toggle a thin room-divider wall on that edge. Blocks movement and line of sight across the boundary; both cells keep their full floor. Click again on the same edge to remove it."

internal fun descriptionFor(asset: ManifestAsset?): String = when (asset) {
    null -> "Erase — removes whatever prop is placed on this tile."
    else -> "${asset.id} — ${asset.tilesW}x${asset.tilesH} tile prop. Click to place, click an occupied tile again to replace, or pick Erase to remove."
}

/** Same [AssetManifest.placeableProps] picker [PaintTool.Prop] uses — `null` means "no sprite" (plain wall texture, the secret-door look). */
@Composable
internal fun SpritePicker(selected: String?, onSelect: (String?) -> Unit) {
    InkSelect(
        selected = selected,
        options = listOf<String?>(null) + AssetManifest.placeableProps.map { it.id },
        label = { it ?: "(none — renders as plain wall)" },
        onSelect = onSelect,
    )
}

/**
 * A dedicated [PropDef] picker for the PROPS/DECORATIONS tool rows — 77+ props and growing made
 * [InkSelect]'s plain scroll-and-hunt list slow to use. Adds a name/id search field and a
 * toggleable tag-chip row (OR across selected tags — a prop matches if it carries ANY checked tag,
 * the usual "faceted filter" reading of a freeform tag set) on top of the same thumbnail+name row
 * layout [InkSelect]'s `itemContent` already used here. Deliberately a NEW component rather than
 * extending [InkSelect] itself — that component is reused as a plain dropdown in ~15 other panels
 * (Actions, Items, Encounters, ...) with no natural "tag" concept, and this picker's closed-button
 * PLUS erase-row PLUS filtered-list shape doesn't map cleanly onto [InkSelect]'s single generic
 * `options: List<T>` anyway.
 *
 * [eraseLabel], when non-null, renders one always-visible "erase" row above the search/filter UI —
 * the PROPS row's null-means-erase option, exempt from both filters since it's not a real prop to
 * search for. [onSelect] is called with `null` only when that row is clicked.
 */
@Composable
internal fun PropPicker(
    props: List<PropDef>,
    selected: PropDef?,
    onSelect: (PropDef?) -> Unit,
    modifier: Modifier = Modifier,
    eraseLabel: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var activeTags by remember { mutableStateOf(setOf<String>()) }
    val allTags = remember(props) { props.flatMap { it.tags }.toSortedSet().toList() }
    val filtered = remember(props, query, activeTags) {
        props.filter { def ->
            (query.isBlank() || def.name.contains(query, ignoreCase = true) || def.id.raw.contains(query, ignoreCase = true)) &&
                (activeTags.isEmpty() || def.tags.any { it in activeTags })
        }.sortedBy { it.id.raw }
    }
    fun spriteOf(def: PropDef): ManifestAsset? = AssetManifest.prop(def.id.raw)

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .border(1.dp, INK_FAINT)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            KText(
                selected?.let { d -> d.name.ifBlank { d.id.raw } } ?: eraseLabel ?: "Select…",
                textStyle = TextStyle(color = INK, fontSize = 13.sp),
            )
        }
        if (open) {
            Column(
                modifier = Modifier
                    .border(1.dp, INK)
                    .background(PAPER)
                    .widthIn(min = 260.dp, max = 300.dp),
            ) {
                if (eraseLabel != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onSelect(null)
                                open = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        KText(eraseLabel, textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
                InkTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(6.dp),
                )
                if (allTags.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                        allTags.forEach { tag ->
                            InkButton(
                                tag,
                                modifier = Modifier.padding(end = 4.dp, bottom = 4.dp),
                                emphasized = tag in activeTags,
                                onClick = { activeTags = if (tag in activeTags) activeTags - tag else activeTags + tag },
                            )
                        }
                    }
                }
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.padding(8.dp)) {
                            InkLabel("No props match")
                        }
                    }
                    filtered.forEach { def ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    onSelect(def)
                                    open = false
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            val bmp = spriteOf(def)?.let { remember(it.file) { SpriteLoader.load(PROPS_DIR + it.file) } }
                            if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                            KText(def.name.ifBlank { def.id.raw }, textStyle = TextStyle(color = INK, fontSize = 13.sp))
                        }
                    }
                }
            }
        }
    }
}

private val TINT_SWATCHES: List<Pair<String, Int?>> = listOf(
    "None" to null,
    "Red" to 0xFFE57373.toInt(),
    "Green" to 0xFF81C784.toInt(),
    "Blue" to 0xFF64B5F6.toInt(),
    "Yellow" to 0xFFFFF176.toInt(),
)

/**
 * docs/51-props-catalog-and-placement.md: the click-existing-to-edit surface for one already-placed
 * [PropPlacement] — rotate (90° at a time, the only granularity the model supports), flip, layer,
 * and a small tint swatch set (not a full color picker — five named presets is enough authoring
 * control for "give this copy a different hue" without building a color-wheel widget). [propDef] is
 * display-only here (name/footprint) — its own fields are edited in the Props tab, not here.
 */
@Composable
internal fun PropInstanceEditorPanel(
    placement: PropPlacement,
    propDef: PropDef?,
    onChange: (PropPlacement) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OverlayEditorPanel(
        title = "PROP: ${propDef?.name?.ifBlank { placement.prop.raw } ?: placement.prop.raw}",
        onDelete = onDelete,
        onClose = onClose,
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("ROTATE", modifier = Modifier.padding(end = 8.dp))
            InkButton("${placement.rotationQuarters * 90}°", onClick = { onChange(placement.copy(rotationQuarters = (placement.rotationQuarters + 1) % 4)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("FLIP", modifier = Modifier.padding(end = 8.dp))
            InkButton(if (placement.flipX) "Flipped" else "Not flipped", emphasized = placement.flipX, onClick = { onChange(placement.copy(flipX = !placement.flipX)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("LAYER", modifier = Modifier.padding(end = 8.dp))
            InkSelect(placement.layer, PropLayer.entries, { it.name }, { onChange(placement.copy(layer = it)) })
        }
        InkLabel("TINT", modifier = Modifier.padding(top = 8.dp))
        Row {
            TINT_SWATCHES.forEach { (label, value) ->
                InkButton(label, modifier = Modifier.padding(end = 4.dp), emphasized = placement.tint == value, onClick = { onChange(placement.copy(tint = value)) })
            }
        }
    }
}

/**
 * docs/52-organic-decoration-placement.md: everything EXCEPT position/rotation, which are set by
 * dragging the decoration itself / its rotate handle on the canvas, not fields here. Same
 * scale/tint/flip/delete shape [PropInstanceEditorPanel] has, minus layer (kept default) and
 * rotate-by-90 (this one rotates freely, by drag, not a button).
 */
@Composable
internal fun DecorationEditorPanel(
    placement: DecorationPlacement,
    propDef: PropDef?,
    onChange: (DecorationPlacement) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OverlayEditorPanel(
        title = "DECORATION: ${propDef?.name?.ifBlank { placement.prop.raw } ?: placement.prop.raw}",
        onDelete = onDelete,
        onClose = onClose,
        modifier = modifier,
    ) {
        InkLabel("Drag it to move, drag the small handle to rotate.", modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("SCALE", modifier = Modifier.padding(end = 8.dp))
            InkStepper((placement.scale * 100).roundToInt(), min = 25, onValueChange = { onChange(placement.copy(scale = it.coerceAtLeast(25) / 100f)) })
            InkLabel("or type", modifier = Modifier.padding(start = 8.dp, end = 4.dp))
            FloatField(placement.scale) { onChange(placement.copy(scale = it.coerceAtLeast(0.05f))) }
            InkLabel("x", modifier = Modifier.padding(start = 2.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            InkLabel("FLIP", modifier = Modifier.padding(end = 8.dp))
            InkButton(if (placement.flipX) "Flipped" else "Not flipped", emphasized = placement.flipX, onClick = { onChange(placement.copy(flipX = !placement.flipX)) })
        }
        InkLabel("TINT", modifier = Modifier.padding(top = 8.dp))
        Row {
            TINT_SWATCHES.forEach { (label, value) ->
                InkButton(label, modifier = Modifier.padding(end = 4.dp), emphasized = placement.tint == value, onClick = { onChange(placement.copy(tint = value)) })
            }
        }
    }
}

// Not private — ArchetypePanel.kt's sprite picker reuses this same thumbnail composable (docs/23).
@Composable
fun PropThumbnail(bmp: ImageBitmap, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(28.dp).background(PAPER)) {
        // Fit-within, not stretch-to-fill — a non-square sprite (most of the medieval-tileset
        // import's Decor sprites are "arbitrary size" per its own readme) used to get squashed to
        // exactly 28x28, same bug as the placed-decoration draw below (found live: "the small
        // preview is correct but the placed decoration is stretched" — actually both were
        // wrong, the thumbnail's distortion was just milder at 28px than the placed one's).
        val box = size.width // square canvas, .height is identical
        val aspect = bmp.width.toFloat() / bmp.height.toFloat()
        val (w, h) = if (aspect >= 1f) box to box / aspect else box * aspect to box
        val dstOffset = IntOffset(((box - w) / 2f).roundToInt(), ((box - h) / 2f).roundToInt())
        drawImage(bmp, dstOffset = dstOffset, dstSize = IntSize(w.roundToInt(), h.roundToInt()))
    }
}

@Composable
internal fun TerrainToolSwatch(tile: TileType, selected: Boolean, onClick: () -> Unit) {
    InkTooltip(descriptionFor(tile)) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(28.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTerrainCell(tile, Rect(Offset.Zero, size), floorPatch = null)
                drawRect(INK, Offset.Zero, size, style = Stroke(if (selected) 2.5f else 1f))
            }
        }
    }
}

@Composable
internal fun WallToolSwatch(selected: Boolean, onClick: () -> Unit) {
    InkTooltip(WALL_DESCRIPTION) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(28.dp)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(INK, Offset(size.width * 0.2f, 0f), Offset(size.width * 0.2f, size.height), strokeWidth = 3f)
                drawRect(INK, Offset.Zero, size, style = Stroke(if (selected) 2.5f else 1f))
            }
        }
    }
}

internal const val GATE_DESCRIPTION =
    "Gate — click near a tile's border to place/extend a portcullis edge (blocks movement, never blocks line of sight — bars, not a solid door). Click an already-placed gate edge to open its editor (sprites, required triggers, delete)."

@Composable
internal fun GateToolSwatch(selected: Boolean, onClick: () -> Unit) {
    InkTooltip(GATE_DESCRIPTION) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(28.dp)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    INK,
                    Offset(size.width * 0.2f, 0f),
                    Offset(size.width * 0.2f, size.height),
                    strokeWidth = 3f,
                    pathEffect = GATE_DASH,
                )
                drawRect(INK, Offset.Zero, size, style = Stroke(if (selected) 2.5f else 1f))
            }
        }
    }
}

@Composable
internal fun SpawnToolSwatch(role: SpawnRole?, selected: Boolean, onClick: () -> Unit) {
    val partySprite = remember { SpriteLoader.load(PARTY_SPRITE_PATH) }
    InkTooltip(descriptionFor(role)) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(28.dp)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (role != null) drawSpawnToken(role, center = Offset(size.width / 2f, size.height / 2f), radius = size.minDimension * 0.4f, partySprite)
                drawRect(INK, Offset.Zero, size, style = Stroke(if (selected) 2.5f else 1f))
            }
        }
    }
}

@Composable
internal fun TriggerToolSwatch(selected: Boolean, onClick: () -> Unit) {
    InkTooltip("Trigger: fires a one-shot effect list when a player-controlled character enters this cell.") {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(28.dp)
                .background(PAPER)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTriggerGlyph(center = Offset(size.width / 2f, size.height / 2f), radius = size.minDimension * 0.4f)
                drawRect(INK, Offset.Zero, size, style = Stroke(if (selected) 2.5f else 1f))
            }
        }
    }
}
