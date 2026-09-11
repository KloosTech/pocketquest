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

    @Serializable
    @SerialName("upgrade")
    data object Upgrade : TriggerContent {
        override val nodeType get() = NodeType.Upgrade
    }
}

/** docs/61-flexible-encounters-and-trigger-zones.md: a named, reusable `Catalog` entry — see [TriggerContent]. */
@Serializable
data class TriggerZoneDef(val id: TriggerZoneId, val name: String = "", val content: TriggerContent)
