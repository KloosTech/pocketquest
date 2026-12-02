package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/** Static. Loaded from the catalog at startup, never mutated at runtime. */
@Serializable
data class Archetype(
    val id: ArchetypeId,
    val name: String,
    val abilities: AbilityScores,
    val baseMaxHp: Int,
    val baseAc: Int,
    val speedTiles: Int,
    val baseMaxAp: Int,
    val baseMaxMana: Int,
    val actions: List<ActionId> = emptyList(),
    val innateModifiers: List<Modifier> = emptyList(),
    val innateDamageSteps: List<DamageStep> = emptyList(),
    val innateHealSteps: List<HealStep> = emptyList(),
    /** docs/21-ai-behavior-spec.md: "different enemies, different AIs" is per-archetype, not per-spawn. `"standard"` is the always-ships-with-a-real-entry built-in default (see `Catalog.defaultAiProfile`), so an archetype that never sets this still behaves exactly as before this field existed. */
    val aiProfile: AiProfileId = AiProfileId("standard"),
    /**
     * docs/23-sprite-rendering.md: a `kind = "character"` id in the asset manifest — `null` keeps
     * the board token as today's faction-colored circle, a real, permanent, supported state, not a
     * migration shim. An archetype with no art drawn for it yet renders correctly forever, not just
     * until someone gets around to it.
     */
    val spriteId: String? = null,
    /** docs/26-character-detail-card.md: authored flavor/lore text, shown as the Inspect card's top banner. */
    val description: String = "",
    /** Shows up as a pickable option in character creation. Purely a UI filter — an archetype can still be spawned as a monster in an EncounterSpec regardless of this flag. */
    val isPlayerCharacter: Boolean = false,
    /**
     * docs/65: the gear a freshly created champion of this archetype starts with. Signature actions live on
     * these items (through `ItemDef.grantsFeature`), so upgrades have an item to attach to. Empty for monsters.
     */
    val startingEquipment: Map<Slot, ItemId> = emptyMap(),
)
