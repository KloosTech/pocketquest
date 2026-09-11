package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.Serializable

/**
 * A hand-authored "how the game works" page — the Guide's non-entity-bound content (Line of Sight,
 * AP vs. movement, damage types & resistance, reactions, save DCs, stacks/expiry). Everything else
 * in the Guide (actions, statuses, archetypes, items) is auto-generated straight from its own entity;
 * this is the one place for prose that isn't about any single entity. See docs/58-guide-system.md.
 */
@Serializable
data class GuidePageDef(
    val id: GuidePageId,
    val title: String,
    /** Groups pages in the Guide's "Rules" tab — free text, not an enum, so a new topic never needs an engine change. Empty sorts first. */
    val category: String = "",
    /** Plain text, paragraphs separated by blank lines — same "no markup, no rich text" convention every other authored text field in this catalog already follows (`ActionDef.description`, `Archetype.description`). */
    val body: String = "",
    /** Manual sort order within [category] — ties broken by [title]. */
    val order: Int = 0,
)
