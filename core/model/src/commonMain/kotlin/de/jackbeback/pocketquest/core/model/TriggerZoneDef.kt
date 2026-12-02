package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * docs/61-flexible-encounters-and-trigger-zones.md: what one [OverworldMarkerZone] actually
 * triggers, centralized into a reusable [TriggerZoneDef] rather than a bare [NodeType] tag inline
 * on the zone — the same definition ("Bandit Ambush," Elite tier, no skip check) can be painted
 * onto many zones across many maps. [nodeType] is always derivable from which case this is; it's
 * never stored redundantly on the zone or the marker.
 */
@Serializable
sealed interface TriggerContent {
    val nodeType: NodeType

    /**
     * [pinned] null = roll from this act's [EncounterPool] at [tier] (today's behavior);
     * non-null = always this exact encounter, no roll, no `RngState` consumed — the "pinned
     * content" doc60 deferred, now expressed here instead of on a graph node.
     *
     * [skipCheck] null = not skippable (today's behavior). Non-null offers the party a check
     * before combat starts (same [EventCheck] shape/flow an [EventChoice] check already has,
     * `:core:run`'s `resolveEncounterSkipCheck`) — success skips the fight outright: the tile
     * goes inert, no gold/loot rolls, `startEncounter` is never called.
     *
     * [winTexture] an assets.json `kind == "floor"` id this tile switches to in
     * `RunState.tileTextureOverrides` once this encounter is won — null means the tile's
     * appearance never changes. Per-run only; the authored `OverworldMapDef.tileTextures` is
     * never written back to.
     */
    @Serializable
    @SerialName("encounter")
    data class Encounter(
        val tier: EncounterTier = EncounterTier.Normal,
        val pinned: EncounterId? = null,
        val skipCheck: EventCheck? = null,
        val winTexture: String? = null,
    ) : TriggerContent {
        override val nodeType get() = NodeType.Encounter
    }

    /** [pinned] null = roll from this act's [EventPool] (today's behavior); non-null = always this exact event. */
    @Serializable
    @SerialName("event")
    data class Event(val pinned: EventId? = null) : TriggerContent {
        override val nodeType get() = NodeType.Event
    }

    /** [pinned] null = roll from this act's [ShopPool] (today's behavior); non-null = always this exact shop. */
    @Serializable
    @SerialName("shop")
    data class Shop(val pinned: ShopId? = null) : TriggerContent {
        override val nodeType get() = NodeType.Shop
    }

    @Serializable
    @SerialName("rest")
    data object Rest : TriggerContent {
        override val nodeType get() = NodeType.Rest
    }

    /**
     * docs/65-item-and-action-upgrades.md's **Teacher**: teaches one equipped item a lesson about an action it
     * grants — an enhancement or a replacement. (Keeps the `upgrade` serial name and [NodeType.Upgrade] so
     * existing maps load unchanged.) Everything a designer might tune is a field here, not a constant in code.
     */
    @Serializable
    @SerialName("upgrade")
    data class Upgrade(
        val title: String = "Teacher",
        val flavor: String = "",
        /** Lessons offered per action. */
        val optionCount: Int = 3,
        /** Gold per lesson; 0 = free. */
        val lessonCost: Int = 0,
        /** Cap on enhancements + replacement per base action on one item. */
        val maxLessonsPerAction: Int = 3,
        val allowReplace: Boolean = true,
        /** A scene shown above the panel: `swordmaster`, `library` or `smithy` (the files under `files/upgrade/`). */
        val scene: String = "swordmaster",
        /** Single-use like Rest unless set. */
        val repeatable: Boolean = false,
    ) : TriggerContent {
        override val nodeType get() = NodeType.Upgrade
    }

    /** docs/65: the **Forge** — enchants an equipped item or adds an affix from [ItemUpgradeDef]'s pool. */
    @Serializable
    @SerialName("forge")
    data class Forge(
        val title: String = "Forge",
        val flavor: String = "",
        val optionCount: Int = 3,
        val enchantBaseCost: Int = 0,
        /** Added per level already on the item, so the 3rd enchant costs more than the 1st. */
        val enchantCostPerLevel: Int = 0,
        val affixCost: Int = 0,
        val maxEnchant: Int = 3,
        val maxAffixes: Int = 2,
        val scene: String = "smithy",
        val repeatable: Boolean = false,
    ) : TriggerContent {
        override val nodeType get() = NodeType.Forge
    }
}

/** docs/61-flexible-encounters-and-trigger-zones.md: a named, reusable `Catalog` entry — see [TriggerContent]. */
@Serializable
data class TriggerZoneDef(val id: TriggerZoneId, val name: String = "", val content: TriggerContent)
