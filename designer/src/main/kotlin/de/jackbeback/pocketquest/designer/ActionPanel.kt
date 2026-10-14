package de.jackbeback.pocketquest.designer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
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
import de.jackbeback.pocketquest.ui.ink.PAPER_SHEET

/**
 * doc20's Action editor — the highest-leverage remaining editor: only "move" exists in any catalog
 * without this, every archetype is combat-dead. Cost/Targeting/Effects match [ActionDef]'s real
 * shape field-for-field (verified against `core/model/.../ActionDef.kt`, not guessed). The preview
 * panel is doc16's stated payoff for `:designer` depending on `:core:rules` — a real `preview()`
 * call against a throwaway 2-entity scenario, not `startEncounter` (no map/party needed for this).
 */
@Composable
fun ActionPanel(catalog: Catalog, onCatalogChange: (Catalog) -> Unit, onPlaytest: (GameState, Catalog) -> Unit, modifier: Modifier = Modifier) {
    var selectedId by remember { mutableStateOf<ActionId?>(catalog.actions.keys.firstOrNull()) }

    fun updateAction(id: ActionId, transform: (ActionDef) -> ActionDef) {
        val current = catalog.actions[id] ?: return
        onCatalogChange(catalog.copy(actions = catalog.actions + (id to transform(current))))
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(modifier = Modifier.width(220.dp).fillMaxHeight().background(PAPER_SHEET).padding(8.dp)) {
            InkLabel("ACTIONS")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(catalog.actions.values.toList()) { action ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selectedId = action.id }
                            .background(if (action.id == selectedId) PAPER else PAPER_SHEET)
                            .padding(8.dp),
                    ) {
                        BasicText(action.name, style = TextStyle(color = INK, fontSize = 13.sp))
                    }
                }
            }
            InkButton(
                "+ New Action",
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onClick = {
                    var n = catalog.actions.size + 1
                    while (ActionId("action$n") in catalog.actions) n++
                    val id = ActionId("action$n")
                    val action = ActionDef(
                        id = id, name = "New Action $n",
                        cost = Cost(action = ActionCost.Main),
                        targeting = Targeting(mode = TargetMode.SingleEntity, range = Range.Melee, shape = Shape.Single),
                        effects = emptyList(),
                    )
                    onCatalogChange(catalog.copy(actions = catalog.actions + (id to action)))
                    selectedId = id
                },
            )
        }

        val action = selectedId?.let { catalog.actions[it] }
        if (action != null) {
            ActionEditor(
                action = action,
                catalog = catalog,
                onChange = { updated -> updateAction(action.id) { updated } },
                onRemove = {
                    onCatalogChange(catalog.copy(actions = catalog.actions - action.id))
                    selectedId = catalog.actions.keys.firstOrNull { it != action.id }
                },
                onPlaytest = onPlaytest,
            )
        } else {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                BasicText("No action selected.", style = TextStyle(color = INK_FAINT, fontSize = 13.sp))
            }
        }
    }
}

@Composable
private fun ActionEditor(action: ActionDef, catalog: Catalog, onChange: (ActionDef) -> Unit, onRemove: () -> Unit, onPlaytest: (GameState, Catalog) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("NAME")
            InkButton("Remove Action", modifier = Modifier.padding(start = 16.dp), onClick = onRemove)
        }
        InkTextField(action.name, onValueChange = { onChange(action.copy(name = it)) }, modifier = Modifier.fillMaxWidth())

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("DESCRIPTION") }
        // docs/25-action-selection-ui.md: flavor/tactical text shown once this action is picked
        // in the battle UI — separate from the auto-generated mechanical effect text.
        InkTextField(
            action.description,
            onValueChange = { onChange(action.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("PROJECTILE SPRITE") }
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
                        BasicText(asset?.id ?: "None (no travel animation)", style = TextStyle(color = INK, fontSize = 13.sp))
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

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("COST") }
        CostEditor(action.cost, catalog) { onChange(action.copy(cost = it)) }

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("TARGETING") }
        TargetingEditor(action.targeting, catalog) { onChange(action.copy(targeting = it)) }

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("EFFECTS") }
        EffectTemplateListEditor(action.effects, catalog, onChange = { onChange(action.copy(effects = it)) })

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("TARGETING PREVIEW") }
        // docs/25-action-selection-ui.md: the same shape grid + auto-generated effect text the
        // in-game Details view shows (ShapePreviewGrid/describeEffects, both public in :ui's
        // ActionDescription.kt) — authors see it update live as Targeting/Effects change, instead
        // of only discovering how it reads once it's live in a playtest.
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapePreviewGrid(remember(action.targeting) { previewShape(action.targeting) }, modifier = Modifier.padding(end = 12.dp))
            BasicText(
                describeEffects(action.effects, catalog).ifBlank { "(no effects yet)" },
                style = TextStyle(color = INK, fontSize = 13.sp),
            )
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("REACTION TRIGGER") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val options: List<ReactionTriggerKind?> = listOf(null) + ReactionTriggerKind.entries
            InkSelect(
                selected = action.reactionTrigger?.kind,
                options = options,
                label = { it?.name ?: "None (not a reaction)" },
                onSelect = { kind -> onChange(action.copy(reactionTrigger = kind?.let(::ReactionTrigger))) },
            )
        }

        Box(modifier = Modifier.padding(top = 16.dp)) { InkLabel("PREVIEW") }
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
                InkLabel("tiles", modifier = Modifier.padding(end = 4.dp))
                InkStepper(movement.tiles, min = 1, onValueChange = { onChange(cost.copy(action = ActionCost.Movement(it))) })
            } else {
                // docs/55-movement-resource-refactor.md: Path-mode movement prices itself off the
                // resolved route and is charged against the movement resource, not AP — showing an
                // AP stepper here too would let content double-charge a pool this action never spends.
                InkLabel("AP", modifier = Modifier.padding(end = 4.dp))
                InkStepper(cost.apCost, onValueChange = { onChange(cost.copy(apCost = it)) })
            }
            InkLabel("mana", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(cost.mana, onValueChange = { onChange(cost.copy(mana = it)) })
            InkLabel("hpCost", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(cost.hpCost, onValueChange = { onChange(cost.copy(hpCost = it)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("charges", modifier = Modifier.padding(end = 8.dp))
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
            InkSelect(targeting.mode, TargetMode.entries, { it.name }, { onChange(targeting.copy(mode = it)) }, modifier = Modifier.padding(end = 8.dp))
            RangeSelect(targeting.range) { onChange(targeting.copy(range = it)) }
            Box(modifier = Modifier.padding(start = 8.dp)) { ShapeEditor(targeting.shape) { onChange(targeting.copy(shape = it)) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            ActionToggleLabel("requires LoS", targeting.requiresLoS) { onChange(targeting.copy(requiresLoS = it)) }
            InkLabel("max targets", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
            InkStepper(targeting.maxTargets, min = 1, onValueChange = { onChange(targeting.copy(maxTargets = it)) })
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

@Composable
private fun ShapeEditor(shape: Shape, onChange: (Shape) -> Unit) {
    val label = when (shape) {
        Shape.Single -> "Single"
        is Shape.Sphere -> "Sphere"
        is Shape.Cone -> "Cone"
        is Shape.Pattern -> "Pattern"
        is Shape.Line -> "Line"
        is Shape.Rect -> "Rect"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkSelect(
            selected = label,
            options = listOf("Single", "Sphere", "Cone", "Line", "Rect"),
            label = { it },
            onSelect = {
                onChange(
                    when (it) {
                        "Single" -> Shape.Single
                        "Sphere" -> Shape.Sphere(2)
                        "Cone" -> Shape.Cone(3, 60)
                        "Line" -> Shape.Line(3)
                        else -> Shape.Rect(2, 2)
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

@Composable
private fun TargetFilterEditor(filter: TargetFilter, catalog: Catalog, onChange: (TargetFilter) -> Unit) {
    // Both rows MUST be inside one Column here — a bare `Row{}; Row{}` with no wrapping layout
    // isn't "one composable" to whatever Compose node actually receives them. The previous version
    // had exactly two Rows at this function's top level, and its call site wrapped the whole call
    // in a Box — Box overlays multiple children at the same origin instead of stacking them, which
    // is what rendered as garbled overlapping text.
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel("faction", modifier = Modifier.padding(end = 4.dp))
            InkSelect(filter.faction, listOf<Faction?>(null) + Faction.entries, { it?.name ?: "Any" }, { onChange(filter.copy(faction = it)) }, modifier = Modifier.padding(end = 12.dp))
            ActionToggleLabel("require alive", filter.requireAlive) { onChange(filter.copy(requireAlive = it)) }
            ActionToggleLabel("exclude self", filter.excludeSelf, modifier = Modifier.padding(start = 12.dp)) { onChange(filter.copy(excludeSelf = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            InkLabel("has status", modifier = Modifier.padding(end = 4.dp))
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
private fun ActionToggleLabel(label: String, value: Boolean, modifier: Modifier = Modifier, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggle(!value) },
    ) {
        BasicText(if (value) "☑" else "☐", style = TextStyle(color = INK, fontSize = 14.sp), modifier = Modifier.padding(end = 4.dp))
        BasicText(label, style = TextStyle(color = INK, fontSize = 12.sp))
    }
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
                onSuccess = { events -> events.forEach { BasicText("• $it", style = TextStyle(color = INK, fontSize = 12.sp)) } },
                onFailure = { e -> BasicText("Can't preview: ${e.message}", style = TextStyle(color = DANGER, fontSize = 12.sp)) },
            )
        }

        // Opens a real playable battle window (same Window Playtest's own button opens, via the
        // same onPlaytest plumbing) instead of just the static Expected-mode preview text above —
        // "caster" (its stats/abilities, so save DCs/attack bonus/HP read true-to-archetype) gets
        // ONLY this one action, no "move", against a synthetic high-HP dummy that never acts, placed
        // exactly this action's own range away so it's immediately usable.
        InkButton(
            "▶ Try Out",
            modifier = Modifier.padding(top = 8.dp),
            onClick = { val (state, cat) = buildTryOutState(catalog, action, casterId); onPlaytest(state, cat) },
        )
    }
}

private val TRYOUT_CASTER_ID = ArchetypeId("__tryoutCaster")
private val TRYOUT_DUMMY_ID = ArchetypeId("__tryoutDummy")
private val TRYOUT_PASSIVE_PROFILE_ID = AiProfileId("__tryoutPassive")

/**
 * Backs the "▶ Try Out" button — a real, playable single-action encounter, not another static
 * preview. [casterArchetypeId]'s own stats/abilities carry over untouched (so save DC/attack bonus/
 * HP read true-to-archetype) but its `actions` list is overridden to JUST [action] — no "move"
 * either, the point is testing this one action in isolation. The opponent is a synthetic "Training
 * Dummy" archetype (1000 HP, an `AiProfileDef` with zero tiers — the same "no legal action this
 * turn" shape `App.kt`'s `runAiTurns` already treats as an immediate, harmless end-of-turn, not a
 * hang, so the dummy just passes every turn). Neither synthetic archetype/profile is written back to
 * [catalog] — both live only in the temporary `Catalog` this returns alongside the `GameState`,
 * exactly what `onPlaytest` (`Main.kt`) already expects.
 */
internal fun buildTryOutState(catalog: Catalog, action: ActionDef, casterArchetypeId: ArchetypeId): Pair<GameState, Catalog> {
    val tryoutCaster = catalog.archetype(casterArchetypeId).copy(id = TRYOUT_CASTER_ID, actions = listOf(action.id))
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
        rng = RngState(seed = 0),
        nextEntityId = 2,
    )
    // Same final step startEncounter() itself takes — without it a fresh state reports nothing
    // revealed/engaged yet, which (on a real fogOfWar map) would skip the dummy's very first turn.
    // This map never sets fogOfWar, so it's a no-op here, but matching startEncounter's own shape
    // means Try Out never silently drifts from how a real encounter actually initializes.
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
