package de.jackbeback.pocketquest.designer

import de.jackbeback.pocketquest.ui.ink.InkCheckbox
import de.jackbeback.pocketquest.designer.graph.EffectListEditor
import de.jackbeback.pocketquest.designer.help.HelpKey
import de.jackbeback.pocketquest.designer.help.HelpLabel
import de.jackbeback.pocketquest.designer.help.HelpTip
import de.jackbeback.pocketquest.designer.help.OptionHelp
import de.jackbeback.pocketquest.designer.help.OptionRow
import de.jackbeback.pocketquest.designer.help.RefContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import tech.kloos.kompound.text.KText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jackbeback.pocketquest.core.model.AbilityScores
import de.jackbeback.pocketquest.core.model.Actor
import de.jackbeback.pocketquest.core.model.ActionCost
import de.jackbeback.pocketquest.core.model.ActionCtx
import de.jackbeback.pocketquest.core.model.ActionDef
import de.jackbeback.pocketquest.core.model.ActionId
import de.jackbeback.pocketquest.core.model.Archetype
import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.AiProfileDef
import de.jackbeback.pocketquest.core.model.AiProfileId
import de.jackbeback.pocketquest.core.model.BattleMap
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.Controller
import de.jackbeback.pocketquest.core.model.Cost
import de.jackbeback.pocketquest.core.model.Entity
import de.jackbeback.pocketquest.core.model.EntityId
import de.jackbeback.pocketquest.core.model.Faction
import de.jackbeback.pocketquest.core.model.GameState
import de.jackbeback.pocketquest.core.model.GridPos
import de.jackbeback.pocketquest.core.model.Health
import de.jackbeback.pocketquest.core.model.ItemDef
import de.jackbeback.pocketquest.core.model.Range
import de.jackbeback.pocketquest.core.model.ReactionTrigger
import de.jackbeback.pocketquest.core.model.ReactionTriggerKind
import de.jackbeback.pocketquest.core.model.Resources
import de.jackbeback.pocketquest.core.model.RngState
import de.jackbeback.pocketquest.core.model.Shape
import de.jackbeback.pocketquest.core.model.StatusDef
import de.jackbeback.pocketquest.core.model.TargetFilter
import de.jackbeback.pocketquest.core.model.TargetMode
import de.jackbeback.pocketquest.core.model.Targeting
import de.jackbeback.pocketquest.core.model.TurnPhase
import de.jackbeback.pocketquest.core.model.TurnState
import de.jackbeback.pocketquest.core.rules.action.preview
import de.jackbeback.pocketquest.core.rules.stat.stats
import de.jackbeback.pocketquest.core.rules.targeting.rangeInTiles
import de.jackbeback.pocketquest.core.rules.targeting.updateEngagedEnemies
import de.jackbeback.pocketquest.core.rules.targeting.updateRevealedTiles
import de.jackbeback.pocketquest.ui.ShapePreviewGrid
import de.jackbeback.pocketquest.ui.describeEffects
import de.jackbeback.pocketquest.ui.previewShape
import de.jackbeback.pocketquest.ui.ink.DANGER
import de.jackbeback.pocketquest.ui.ink.INK
import de.jackbeback.pocketquest.ui.ink.INK_FAINT
import de.jackbeback.pocketquest.ui.ink.InkButton
import de.jackbeback.pocketquest.ui.ink.InkLabel
import de.jackbeback.pocketquest.ui.ink.InkSelect
import de.jackbeback.pocketquest.ui.ink.InkStepper
import de.jackbeback.pocketquest.ui.ink.InkTextField
import de.jackbeback.pocketquest.ui.ink.PAPER
import kotlin.random.Random

/**
 * doc20's Action editor — the highest-leverage remaining editor: only "move" exists in any catalog
 * without this, every archetype is combat-dead. Cost/Targeting/Effects match [ActionDef]'s real
 * shape field-for-field (verified against `core/model/.../ActionDef.kt`, not guessed). The preview
 * panel is doc16's stated payoff for `:designer` depending on `:core:rules` — a real `preview()`
 * call against a throwaway 2-entity scenario, not `startEncounter` (no map/party needed for this).
 */
@Composable
fun ActionPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, onPlaytest: (GameState, Catalog) -> Unit, modifier: Modifier = Modifier) {
    fun updateAction(id: ActionId, transform: (ActionDef) -> ActionDef) {
        val current = catalog.actions[id] ?: return
        onCatalogChange(catalog.copy(actions = catalog.actions + (id to transform(current))))
    }

    CatalogListDetailPanel(
        entries = catalog.actions.values.toList(),
        idOf = { it.id },
        labelOf = { it.name },
        title = "ACTIONS",
        newButtonLabel = "+ New Action",
        onNew = {
            val id = freshId(catalog.actions.size, "action", ::ActionId) { it in catalog.actions }
            val action = ActionDef(
                id = id, name = "New Action",
                cost = Cost(action = ActionCost.Main),
                targeting = Targeting(mode = TargetMode.SingleEntity, range = Range.Melee, shape = Shape.Single),
                effects = emptyList(),
            )
            onCatalogChange(catalog.copy(actions = catalog.actions + (id to action)))
            id
        },
        modifier = modifier,
        noSelectionText = "No action selected.",
    ) { action, selectId ->
        ActionEditor(
            action = action,
            catalog = catalog,
            onChange = { updated -> updateAction(action.id) { updated } },
            onRemove = {
                onCatalogChange(catalog.copy(actions = catalog.actions - action.id))
                selectId(catalog.actions.keys.firstOrNull { it != action.id })
            },
            onPlaytest = onPlaytest,
        )
    }
}

@Composable
private fun ActionEditor(action: ActionDef, catalog: Catalog, onChange: (ActionDef) -> Unit, onRemove: () -> Unit, onPlaytest: (GameState, Catalog) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpLabel("NAME", HelpKey.ActName)
            InkButton("Remove Action", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(action.name, onValueChange = { onChange(action.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("DESCRIPTION", HelpKey.ActDescription) }
        // docs/25-action-selection-ui.md: flavor/tactical text shown once this action is picked
        // in the battle UI — separate from the auto-generated mechanical effect text.
        InkTextField(
            action.description,
            onValueChange = { onChange(action.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("PROJECTILE SPRITE", HelpKey.ActProjectile) }
        var justImportedSprite by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val spriteOptions = AssetManifest.projectileSprites
            val currentSprite = spriteOptions.find { it.id == action.projectileSprite }
            InkSelect(
                selected = currentSprite,
                options = listOf<ManifestAsset?>(null) + spriteOptions,
                label = { it?.id ?: "None (no travel animation)" },
                onSelect = { asset -> onChange(action.copy(projectileSprite = asset?.id)) },
                modifier = Modifier.width(220.dp),
                itemContent = { asset ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val bmp = asset?.let { remember(it.file) { SpriteLoader.load(PROPS_DIR + it.file) } }
                        if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(end = 6.dp))
                        KText(asset?.id ?: "None (no travel animation)", textStyle = TextStyle(color = INK, fontSize = 13.sp))
                    }
                },
            )
            if (currentSprite != null) {
                val bmp = remember(currentSprite.file) { SpriteLoader.load(PROPS_DIR + currentSprite.file) }
                if (bmp != null) PropThumbnail(bmp, modifier = Modifier.padding(start = 8.dp))
            }
            InkButton(
                "Import…",
                modifier = Modifier.padding(start = 8.dp),
                onClick = {
                    val source = chooseImageFile() ?: return@InkButton
                    val imported = AssetManifest.importSprite(source, kind = "projectile") ?: return@InkButton
                    onChange(action.copy(projectileSprite = imported.id))
                    justImportedSprite = true
                },
            )
        }
        // docs/28: this list updates live, but Playtest reads through :ui's packaged Compose
        // Resources, baked in at build time — it won't see a just-imported file until :designer
        // itself is fully restarted. Only shown right after an import, not permanently.
        if (justImportedSprite) {
            InkLabel("Imported — restart :designer:run to see it in Playtest.", modifier = Modifier.padding(top = 4.dp))
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("COST", HelpKey.CostAction) }
        CostEditor(action.cost, catalog) { onChange(action.copy(cost = it)) }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("TARGETING", HelpKey.TgtHeader) }
        // docs/25-action-selection-ui.md: the shape grid + auto-generated effect text the in-game
        // Details view shows (ShapePreviewGrid/describeEffects, both public in :ui's
        // ActionDescription.kt), placed next to the editor that defines it — authors see it update
        // live as Targeting/Effects change, instead of only discovering how it reads once it's live
        // in a playtest.
        Row {
            TargetingEditor(action.targeting, catalog) { onChange(action.copy(targeting = it)) }
            Column(modifier = Modifier.padding(start = 16.dp)) {
                HelpLabel("TARGETING PREVIEW", HelpKey.ActTargetingPreview)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    ShapePreviewGrid(remember(action.targeting) { previewShape(action.targeting) }, modifier = Modifier.padding(end = 12.dp))
                    KText(
                        describeEffects(action.effects, catalog).ifBlank { "(no effects yet)" },
                        textStyle = TextStyle(color = INK, fontSize = 13.sp),
                    )
                }
            }
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("EFFECTS", HelpKey.ActEffects) }
        EffectListEditor(action.effects, catalog, owner = "action:${action.id.raw}", onChange = { onChange(action.copy(effects = it)) }, refContext = RefContext.Action)

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("REACTION TRIGGER", HelpKey.ActReactionTrigger) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val options: List<ReactionTriggerKind?> = listOf(null) + ReactionTriggerKind.entries
            InkSelect(
                selected = action.reactionTrigger?.kind,
                options = options,
                label = { it?.name ?: "None (not a reaction)" },
                onSelect = { kind -> onChange(action.copy(reactionTrigger = kind?.let(::ReactionTrigger))) },
            )
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { HelpLabel("PREVIEW", HelpKey.ActPreview) }
        PreviewPanel(action, catalog, onPlaytest)
    }
}

@Composable
private fun CostEditor(cost: Cost, catalog: Catalog, onChange: (Cost) -> Unit) {
    // Same fix as TargetFilterEditor/TargetingEditor — two sibling Rows need an explicit Column.
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkSelect(
                selected = cost.action.kindLabel(),
                options = listOf("Main", "Quick", "Reaction", "Movement", "Free"),
                label = { it },
                itemContent = { OptionRow(OptionHelp(costKey(it))) },
                onSelect = { kind ->
                    val newAction = when (kind) {
                        "Main" -> ActionCost.Main
                        "Quick" -> ActionCost.Quick
                        "Reaction" -> ActionCost.Reaction
                        "Movement" -> ActionCost.Movement(6)
                        else -> ActionCost.Free
                    }
                    onChange(cost.copy(action = newAction))
                },
                modifier = Modifier.padding(end = 8.dp),
            )
            val movement = cost.action as? ActionCost.Movement
            if (movement != null) {
                HelpLabel("tiles", HelpKey.CostMovement, modifier = Modifier.padding(end = 4.dp))
                InkStepper(movement.tiles, min = 1, onValueChange = { onChange(cost.copy(action = ActionCost.Movement(it))) })
            } else {
                // docs/55-movement-resource-refactor.md: Path-mode movement prices itself off the
                // resolved route and is charged against the movement resource, not AP — showing an
                // AP stepper here too would let content double-charge a pool this action never spends.
                HelpLabel("AP", HelpKey.CostAp, modifier = Modifier.padding(end = 4.dp))
                InkStepper(cost.apCost, onValueChange = { onChange(cost.copy(apCost = it)) })
            }
            HelpLabel("mana", HelpKey.CostMana, modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(cost.mana, onValueChange = { onChange(cost.copy(mana = it)) })
            HelpLabel("hpCost", HelpKey.CostHp, modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(cost.hpCost, onValueChange = { onChange(cost.copy(hpCost = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            HelpLabel("charges", HelpKey.CostCharges, modifier = Modifier.padding(end = 8.dp))
            val items = catalog.items.values.toList()
            if (items.isEmpty()) {
                InkLabel("no items yet")
            } else {
                InkSelect(
                    cost.charges?.let { id -> items.find { it.id == id } },
                    listOf<ItemDef?>(null) + items,
                    { it?.name ?: "None" },
                    { onChange(cost.copy(charges = it?.id)) },
                )
            }
        }
    }
}

private fun costKey(kind: String): HelpKey = when (kind) {
    "Main" -> HelpKey.CostMain
    "Quick" -> HelpKey.CostQuick
    "Reaction" -> HelpKey.CostReaction
    "Movement" -> HelpKey.CostMovement
    else -> HelpKey.CostFree
}

private fun TargetMode.helpKey(): HelpKey = when (this) {
    TargetMode.SelfOnly -> HelpKey.TgtModeSelf
    TargetMode.SingleEntity -> HelpKey.TgtModeSingle
    TargetMode.Point -> HelpKey.TgtModePoint
    TargetMode.Direction -> HelpKey.TgtModeDirection
    TargetMode.Path -> HelpKey.TgtModePath
}

private fun ActionCost.kindLabel(): String = when (this) {
    ActionCost.Main -> "Main"
    ActionCost.Quick -> "Quick"
    ActionCost.Reaction -> "Reaction"
    is ActionCost.Movement -> "Movement"
    ActionCost.Free -> "Free"
}

@Composable
private fun TargetingEditor(targeting: Targeting, catalog: Catalog, onChange: (Targeting) -> Unit) {
    // See TargetFilterEditor's comment — same fix, same reason: multiple sibling emits need an
    // explicit Column, not an incidental one inherited from whatever the caller happens to be.
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkSelect(targeting.mode, TargetMode.entries, { it.name }, { onChange(targeting.copy(mode = it)) }, modifier = Modifier.padding(end = 8.dp), itemContent = { OptionRow(OptionHelp(it.helpKey())) })
            HelpTip(HelpKey.TgtRange) { RangeSelect(targeting.range) { onChange(targeting.copy(range = it)) } }
            HelpTip(HelpKey.TgtShape, Modifier.padding(start = 8.dp)) { ShapeEditor(targeting.shape) { onChange(targeting.copy(shape = it)) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            ActionToggleLabel("requires LoS", HelpKey.TgtLoS, targeting.requiresLoS) { onChange(targeting.copy(requiresLoS = it)) }
            HelpLabel("max targets", HelpKey.TgtMaxTargets, modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(targeting.maxTargets, min = 1, onValueChange = { onChange(targeting.copy(maxTargets = it)) })
            HelpLabel("min range", HelpKey.TgtMinRange, modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(targeting.minRange, min = 0, onValueChange = { onChange(targeting.copy(minRange = it)) })
        }
        val shape = targeting.shape
        if (shape is Shape.Pattern) {
            Row(modifier = Modifier.padding(top = 4.dp)) {
                Column {
                    InkLabel("cardinal (N/E/S/W)")
                    // Baseline facing is East (1,0), so the caster stands one tile West of the anchor.
                    PatternMaskEditor(shape.cardinal, casterOffset = GridPos(-1, 0)) { onChange(targeting.copy(shape = shape.copy(cardinal = it))) }
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    InkLabel("diagonal (NE/SE/SW/NW)")
                    // Baseline facing is South-East (1,1), so the caster stands one tile North-West of the anchor.
                    PatternMaskEditor(shape.diagonal, casterOffset = GridPos(-1, -1)) { onChange(targeting.copy(shape = shape.copy(diagonal = it))) }
                }
            }
        }
        Box(modifier = Modifier.padding(top = 4.dp)) {
            TargetFilterEditor(targeting.filter, catalog) { onChange(targeting.copy(filter = it)) }
        }
    }
}

@Composable
private fun RangeSelect(range: Range, onChange: (Range) -> Unit) {
    val label = when (range) {
        Range.Melee -> "Melee"
        Range.SelfRange -> "Self"
        is Range.Tiles -> "Tiles"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = label,
            options = listOf("Melee", "Tiles", "Self"),
            label = { it },
            onSelect = { onChange(if (it == "Melee") Range.Melee else if (it == "Self") Range.SelfRange else Range.Tiles(4)) },
            modifier = Modifier.padding(end = 4.dp),
        )
        (range as? Range.Tiles)?.let { InkStepper(it.n, min = 1, onValueChange = { n -> onChange(Range.Tiles(n)) }) }
    }
}

private val DEFAULT_PATTERN = Shape.Pattern(cardinal = setOf(GridPos(0, 0), GridPos(1, 0)), diagonal = setOf(GridPos(0, 0), GridPos(1, 1)))

@Composable
private fun ShapeEditor(shape: Shape, onChange: (Shape) -> Unit) {
    val label = when (shape) {
        Shape.Single -> "Single"
        is Shape.Sphere -> "Sphere"
        is Shape.Cone -> "Cone"
        is Shape.Line -> "Line"
        is Shape.Rect -> "Rect"
        is Shape.Pattern -> "Pattern"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = label,
            options = listOf("Single", "Sphere", "Cone", "Line", "Rect", "Pattern"),
            label = { it },
            onSelect = {
                onChange(
                    when (it) {
                        "Single" -> Shape.Single
                        "Sphere" -> Shape.Sphere(2)
                        "Cone" -> Shape.Cone(3, 60)
                        "Line" -> Shape.Line(3)
                        "Rect" -> Shape.Rect(2, 2)
                        else -> DEFAULT_PATTERN
                    },
                )
            },
            modifier = Modifier.padding(end = 4.dp),
        )
        when (shape) {
            is Shape.Sphere -> InkStepper(shape.radius, min = 1, onValueChange = { onChange(Shape.Sphere(it)) })
            is Shape.Cone -> {
                InkStepper(shape.length, min = 1, onValueChange = { onChange(shape.copy(length = it)) })
                InkStepper(shape.degrees, min = 1, onValueChange = { onChange(shape.copy(degrees = it)) })
            }
            is Shape.Line -> InkStepper(shape.length, min = 1, onValueChange = { onChange(Shape.Line(it)) })
            is Shape.Rect -> {
                InkStepper(shape.width, min = 1, onValueChange = { onChange(shape.copy(width = it)) })
                InkStepper(shape.height, min = 1, onValueChange = { onChange(shape.copy(height = it)) })
            }
            Shape.Single, is Shape.Pattern -> Unit
        }
    }
}

/**
 * Click-to-toggle authoring grid for one [Shape.Pattern] mask (cardinal or diagonal) — offsets
 * -3..3 in both axes, big enough for every shape size in the catalog today. The center cell (0,0)
 * is the anchor the mask gets stamped on at eval time ([de.jackbeback.pocketquest.core.rules.targeting.tilesInShape]),
 * marked with a heavier border; it toggles like any other cell (an author can exclude the anchor
 * tile itself, e.g. for a donut-shaped burst). [casterOffset] renders a fixed illustrative marker
 * for where the caster stands relative to the anchor — same "illustrative, not exact" convention
 * [de.jackbeback.pocketquest.ui.previewShape] already uses (the real in-game distance depends on
 * minRange/maxRange and where the player actually aims; this always shows the one-tile-away case,
 * which is what melee authoring needs to reason about).
 */
@Composable
private fun PatternMaskEditor(mask: Set<GridPos>, casterOffset: GridPos, onChange: (Set<GridPos>) -> Unit) {
    Column {
        for (row in -3..3) {
            Row {
                for (col in -3..3) {
                    val offset = GridPos(col, row)
                    val selected = offset in mask
                    val isAnchor = offset == GridPos(0, 0)
                    val isCaster = offset == casterOffset
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .border((if (isAnchor) 2 else 1).dp, if (isAnchor) INK else INK_FAINT)
                            .background(if (isCaster) Color(0xFF2E7D32) else if (selected) Color(0xFFB71C1C) else PAPER)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onChange(if (selected) mask - offset else mask + offset)
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetFilterEditor(filter: TargetFilter, catalog: Catalog, onChange: (TargetFilter) -> Unit) {
    // Both rows MUST be inside one Column here — a bare `Row{}; Row{}` with no wrapping layout
    // isn't "one composable" to whatever Compose node actually receives them. The previous version
    // had exactly two Rows at this function's top level, and its call site wrapped the whole call
    // in a Box — Box overlays multiple children at the same origin instead of stacking them, which
    // is what rendered as garbled overlapping text.
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HelpLabel("faction", HelpKey.TgtFaction, modifier = Modifier.padding(end = 4.dp))
            InkSelect(filter.faction, listOf<Faction?>(null) + Faction.entries, { it?.name ?: "Any" }, { onChange(filter.copy(faction = it)) }, modifier = Modifier.padding(end = 12.dp))
            ActionToggleLabel("require alive", HelpKey.TgtAlive, filter.requireAlive) { onChange(filter.copy(requireAlive = it)) }
            ActionToggleLabel("exclude self", HelpKey.TgtExcludeSelf, filter.excludeSelf, modifier = Modifier.padding(start = 12.dp)) { onChange(filter.copy(excludeSelf = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            HelpLabel("has status", HelpKey.TgtHasStatus, modifier = Modifier.padding(end = 4.dp))
            val statuses = catalog.statuses.values.toList()
            if (statuses.isEmpty()) {
                InkLabel("no statuses yet")
            } else {
                InkSelect(
                    filter.hasStatus?.let { id -> statuses.find { it.id == id } },
                    listOf<StatusDef?>(null) + statuses,
                    { it?.name ?: "Any" },
                    { onChange(filter.copy(hasStatus = it?.id)) },
                )
            }
        }
    }
}

@Composable
private fun ActionToggleLabel(label: String, help: HelpKey, value: Boolean, modifier: Modifier = Modifier, onToggle: (Boolean) -> Unit) {
    HelpTip(help, modifier) { InkCheckbox(label, value, onToggle) }
}

/**
 * doc16's stated payoff for `:designer` depending on `:core:rules`: a real numeric preview against
 * the actual engine, not a mock. Builds a throwaway 2-entity scenario (no map/party needed — just
 * enough state for `preview()`'s `Expected`-mode resolver run) rather than `startEncounter`, which
 * needs an `EncounterSpec`/`BattleMapDef` this panel has no reason to require.
 */
@Composable
private fun PreviewPanel(action: ActionDef, catalog: Catalog, onPlaytest: (GameState, Catalog) -> Unit) {
    val archetypes = catalog.archetypes.values.toList()
    if (archetypes.isEmpty()) {
        InkLabel("Add an archetype first to preview against.")
        return
    }
    var casterId by remember(archetypes) { mutableStateOf(archetypes.first().id) }
    var targetId by remember(archetypes) { mutableStateOf(archetypes.first().id) }

    // Same fix as CostEditor/TargetingEditor/TargetFilterEditor — an explicit Column, not an
    // incidental one inherited from whatever the caller happens to be.
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("caster", modifier = Modifier.padding(end = 4.dp))
            InkSelect(
                archetypes.find { it.id == casterId } ?: archetypes.first(),
                archetypes,
                { it.name },
                { casterId = it.id },
                modifier = Modifier.padding(end = 12.dp),
            )
            InkLabel("target", modifier = Modifier.padding(end = 4.dp))
            InkSelect(
                archetypes.find { it.id == targetId } ?: archetypes.first(),
                archetypes,
                { it.name },
                { targetId = it.id },
            )
        }

        val result = runCatching { previewAction(catalog, action, casterId, targetId) }
        Column(modifier = Modifier.padding(top = 8.dp)) {
            result.fold(
                onSuccess = { events -> events.forEach { KText("• $it", textStyle = TextStyle(color = INK, fontSize = 12.sp)) } },
                onFailure = { e -> KText("Can't preview: ${e.message}", textStyle = TextStyle(color = DANGER, fontSize = 12.sp)) },
            )
        }

        // Opens a real playable battle window (same Window Playtest's own button opens, via the
        // same onPlaytest plumbing) instead of just the static Expected-mode preview text above —
        // "caster" (its stats/abilities, so save DCs/attack bonus/HP read true-to-archetype) gets
        // ONLY this action plus "move" (so the author can reposition before trying the attack),
        // against a synthetic high-HP dummy that never acts, placed exactly this action's own range
        // away so it's immediately usable.
        InkButton(
            "▶ Try Out",
            modifier = Modifier.padding(top = 8.dp),
            onClick = { val (state, cat) = buildTryOutState(catalog, action, casterId); onPlaytest(state, cat) },
        )

        // Same real-playable-window plumbing as "▶ Try Out" above, but for actions with
        // maxTargets > 1 and an AoE shape — one dummy alone can't show whether/how the action
        // actually spreads across several targets. Keyed by action.id so switching actions starts
        // the picker collapsed and empty rather than carrying over a stale, differently-shaped set.
        var showMultiPicker by remember(action.id) { mutableStateOf(false) }
        var dummyOffsets by remember(action.id) { mutableStateOf(emptySet<GridPos>()) }
        InkButton(
            "▶ Try Out (Multi-Target)",
            modifier = Modifier.padding(top = 8.dp),
            onClick = { showMultiPicker = !showMultiPicker },
        )
        if (showMultiPicker) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                DummyPlacementGrid(dummyOffsets) { offset ->
                    dummyOffsets = if (offset in dummyOffsets) dummyOffsets - offset else dummyOffsets + offset
                }
                InkLabel("${dummyOffsets.size} dummies selected", modifier = Modifier.padding(top = 4.dp))
                if (dummyOffsets.isNotEmpty()) {
                    InkButton(
                        "Start",
                        modifier = Modifier.padding(top = 4.dp),
                        onClick = { val (state, cat) = buildMultiTryOutState(catalog, action, casterId, dummyOffsets); onPlaytest(state, cat) },
                    )
                }
            }
        }
    }
}

/**
 * Click-to-toggle grid for placing training dummies around the caster for "▶ Try Out
 * (Multi-Target)" — same visual/interaction idiom as [PatternMaskEditor] (20dp bordered cells,
 * click toggles membership in [selected]), but for absolute dummy placement rather than shape
 * authoring. Offsets -6..6 both axes: generous enough for every range/shape combo in the catalog
 * today (max range 6, max shape extent ~4) without needing this panel to duplicate
 * `previewShape`'s adaptive extent-sizing logic. The origin cell (0,0) is the caster marker (same
 * green as [PatternMaskEditor]'s `casterOffset`) but isn't clickable — no dummy on the caster's own
 * tile, since occupancy is one entity per tile.
 */
@Composable
private fun DummyPlacementGrid(selected: Set<GridPos>, onToggle: (GridPos) -> Unit) {
    Column {
        for (row in -6..6) {
            Row {
                for (col in -6..6) {
                    val offset = GridPos(col, row)
                    val isCaster = offset == GridPos(0, 0)
                    val isSelected = offset in selected
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .border(1.dp, INK_FAINT)
                            .background(if (isCaster) Color(0xFF2E7D32) else if (isSelected) Color(0xFFB71C1C) else PAPER)
                            .let { m ->
                                if (isCaster) m else m.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggle(offset) }
                            },
                    )
                }
            }
        }
    }
}

private val TRYOUT_CASTER_ID = ArchetypeId("__tryoutCaster")
private val TRYOUT_DUMMY_ID = ArchetypeId("__tryoutDummy")
private val TRYOUT_PASSIVE_PROFILE_ID = AiProfileId("__tryoutPassive")

/**
 * Backs the "▶ Try Out" button — a real, playable single-action encounter, not another static
 * preview. [casterArchetypeId]'s own stats/abilities carry over untouched (so save DC/attack bonus/
 * HP read true-to-archetype) but its `actions` list is overridden to just [action] plus "move"
 * ([MOVE_ACTION_ID], via [ensureMoveAction] so it's guaranteed to resolve even if this catalog never
 * authored it) — the author needs to reposition relative to the dummy before many actions (melee
 * range, a Pattern's min range, an off-axis Cone/Line) even read as intended, not just cast them from
 * their spawn tile. The opponent is a synthetic "Training Dummy" archetype (1000 HP, an
 * `AiProfileDef` with zero tiers — the same "no legal action this turn" shape `App.kt`'s
 * `runAiTurns` already treats as an immediate, harmless end-of-turn, not a hang, so the dummy just
 * passes every turn). Neither synthetic archetype/profile is written back to [catalog] — both live
 * only in the temporary `Catalog` this returns alongside the `GameState`, exactly what `onPlaytest`
 * (`Main.kt`) already expects.
 */
internal fun buildTryOutState(catalog: Catalog, action: ActionDef, casterArchetypeId: ArchetypeId): Pair<GameState, Catalog> {
    val catalog = catalog.ensureMoveAction()
    val tryoutActions = listOf(MOVE_ACTION_ID, action.id).distinct()
    val tryoutCaster = catalog.archetype(casterArchetypeId).copy(id = TRYOUT_CASTER_ID, actions = tryoutActions)
    val tryoutDummy = Archetype(
        id = TRYOUT_DUMMY_ID,
        name = "Training Dummy",
        abilities = AbilityScores(10, 10, 10, 10, 10, 10),
        baseMaxHp = 1000,
        baseAc = 10,
        speedTiles = 0,
        baseMaxAp = 0,
        baseMaxMana = 0,
        aiProfile = TRYOUT_PASSIVE_PROFILE_ID,
    )
    val passiveProfile = AiProfileDef(id = TRYOUT_PASSIVE_PROFILE_ID, name = "Passive", tiers = emptyList())
    val tempCatalog = catalog.copy(
        archetypes = catalog.archetypes + (tryoutCaster.id to tryoutCaster) + (tryoutDummy.id to tryoutDummy),
        aiProfiles = catalog.aiProfiles + (passiveProfile.id to passiveProfile),
        // docs/59-action-upgrades.md's Test Upgrade Event button passes a locally-patched ActionDef
        // that (deliberately) keeps its base id rather than minting a synthetic one — this overlay
        // makes that id actually resolve to the patched version everywhere downstream, instead of
        // silently falling back to catalog's own unpatched entry. A no-op for the plain "▶ Try Out"
        // button, which always passes the exact same object catalog.actions already has under that id.
        actions = catalog.actions + (action.id to action),
    )

    fun spawn(id: Long, archetype: ArchetypeId, pos: GridPos, faction: Faction, controller: Controller): Entity {
        val preliminary = Entity(EntityId(id), archetype, pos, health = null, resources = null, actor = Actor(faction, controller))
        val stats = preliminary.stats(tempCatalog)
        return preliminary.copy(health = Health(stats.maxHp), resources = Resources(ap = stats.maxAp, mana = stats.maxMana, movement = stats.speedTiles))
    }

    // Placed exactly the action's own range apart, straight line, so it's immediately usable with
    // no movement — matches previewAction()'s own melee placement (1 tile) when range is Melee/Self.
    val range = rangeInTiles(action.targeting.range).coerceAtLeast(1)
    val width = range + 4
    val height = 5
    val row = height / 2
    val caster = spawn(0, tryoutCaster.id, GridPos(1, row), Faction.Player, Controller.Human)
    val dummy = spawn(1, tryoutDummy.id, GridPos(1 + range, row), Faction.Enemy, Controller.Ai(passiveProfile.id))

    val state = GameState(
        entities = listOf(caster, dummy),
        map = BattleMap(width = width, height = height),
        turn = TurnState(round = 1, order = listOf(caster.id, dummy.id), activeIndex = 0, phase = TurnPhase.Start),
        // A fresh seed per click, not the reproducible-replay seed = 0 tests/save-load rely on —
        // Try Out exists to see how an action's rolls actually land (RollSave's onSuccess vs
        // onFail branches included), so it must vary run to run like a real encounter would.
        rng = RngState(seed = Random.nextLong()),
        nextEntityId = 2,
    )
    // Same final step startEncounter() itself takes — without it a fresh state reports nothing
    // revealed/engaged yet, which (on a real fogOfWar map) would skip the dummy's very first turn.
    // This map never sets fogOfWar, so it's a no-op here, but matching startEncounter's own shape
    // means Try Out never silently drifts from how a real encounter actually initializes.
    return (updateEngagedEnemies(updateRevealedTiles(state)) to tempCatalog)
}

/**
 * Backs "▶ Try Out (Multi-Target)" — same shape as [buildTryOutState] (synthetic caster + "move" +
 * this action, synthetic passive Training Dummy archetype, fresh RNG seed, same final
 * `updateEngagedEnemies(updateRevealedTiles(...))` step), except it spawns one dummy per offset in
 * [dummyOffsets] (author-clicked in [DummyPlacementGrid], relative to the caster) instead of a
 * single dummy at a fixed range-distance tile. Offsets can be negative, so everything is translated
 * by the bounding box of `dummyOffsets ∪ {(0,0)}` (plus a 1-tile margin) before spawning, so every
 * entity lands in-bounds on the synthetic [BattleMap].
 */
internal fun buildMultiTryOutState(catalog: Catalog, action: ActionDef, casterArchetypeId: ArchetypeId, dummyOffsets: Set<GridPos>): Pair<GameState, Catalog> {
    val catalog = catalog.ensureMoveAction()
    val tryoutActions = listOf(MOVE_ACTION_ID, action.id).distinct()
    val tryoutCaster = catalog.archetype(casterArchetypeId).copy(id = TRYOUT_CASTER_ID, actions = tryoutActions)
    val tryoutDummy = Archetype(
        id = TRYOUT_DUMMY_ID,
        name = "Training Dummy",
        abilities = AbilityScores(10, 10, 10, 10, 10, 10),
        baseMaxHp = 1000,
        baseAc = 10,
        speedTiles = 0,
        baseMaxAp = 0,
        baseMaxMana = 0,
        aiProfile = TRYOUT_PASSIVE_PROFILE_ID,
    )
    val passiveProfile = AiProfileDef(id = TRYOUT_PASSIVE_PROFILE_ID, name = "Passive", tiers = emptyList())
    val tempCatalog = catalog.copy(
        archetypes = catalog.archetypes + (tryoutCaster.id to tryoutCaster) + (tryoutDummy.id to tryoutDummy),
        aiProfiles = catalog.aiProfiles + (passiveProfile.id to passiveProfile),
        actions = catalog.actions + (action.id to action),
    )

    fun spawn(id: Long, archetype: ArchetypeId, pos: GridPos, faction: Faction, controller: Controller): Entity {
        val preliminary = Entity(EntityId(id), archetype, pos, health = null, resources = null, actor = Actor(faction, controller))
        val stats = preliminary.stats(tempCatalog)
        return preliminary.copy(health = Health(stats.maxHp), resources = Resources(ap = stats.maxAp, mana = stats.maxMana, movement = stats.speedTiles))
    }

    val allPoints = dummyOffsets + GridPos(0, 0)
    val minCol = allPoints.minOf { it.col }
    val minRow = allPoints.minOf { it.row }
    val maxCol = allPoints.maxOf { it.col }
    val maxRow = allPoints.maxOf { it.row }
    val margin = 1
    fun translate(p: GridPos) = GridPos(p.col - minCol + margin, p.row - minRow + margin)
    val width = (maxCol - minCol) + 1 + margin * 2
    val height = (maxRow - minRow) + 1 + margin * 2

    val caster = spawn(0, tryoutCaster.id, translate(GridPos(0, 0)), Faction.Player, Controller.Human)
    val dummies = dummyOffsets.sortedWith(compareBy({ it.col }, { it.row })).mapIndexed { i, offset ->
        spawn(i + 1L, tryoutDummy.id, translate(offset), Faction.Enemy, Controller.Ai(passiveProfile.id))
    }

    val state = GameState(
        entities = listOf(caster) + dummies,
        map = BattleMap(width = width, height = height),
        turn = TurnState(round = 1, order = listOf(caster.id) + dummies.map { it.id }, activeIndex = 0, phase = TurnPhase.Start),
        rng = RngState(seed = Random.nextLong()),
        nextEntityId = dummies.size + 1L,
    )
    return (updateEngagedEnemies(updateRevealedTiles(state)) to tempCatalog)
}

private fun previewAction(catalog: Catalog, action: ActionDef, casterArchetype: ArchetypeId, targetArchetype: ArchetypeId): List<String> {
    fun spawn(id: Long, archetype: ArchetypeId, pos: GridPos, faction: Faction): Entity {
        val preliminary = Entity(EntityId(id), archetype, pos, health = null, resources = null, actor = Actor(faction, Controller.Human))
        val stats = preliminary.stats(catalog)
        return preliminary.copy(health = Health(stats.maxHp), resources = Resources(ap = stats.maxAp, mana = stats.maxMana, movement = stats.speedTiles))
    }
    val caster = spawn(0, casterArchetype, GridPos(0, 0), Faction.Player)
    val target = spawn(1, targetArchetype, GridPos(1, 0), Faction.Enemy)
    val state = GameState(
        entities = listOf(caster, target),
        map = BattleMap(width = 5, height = 5),
        turn = TurnState(round = 1, order = listOf(caster.id, target.id), activeIndex = 0, phase = TurnPhase.Start),
        rng = RngState(seed = 0),
        nextEntityId = 2,
    )
    val ctx = ActionCtx(caster = caster.id, targets = listOf(target.id), point = target.pos)
    val result = preview(state, caster.id, action.id, ctx, catalog.copy(actions = catalog.actions + (action.id to action)))
    return result.events.map { it.toString() }
}
