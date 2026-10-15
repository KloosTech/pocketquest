package de.jackbeback.pocketquest.designer.help

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * One piece of in-place help: what a thing is ([text]), an optional worked [example], and — for a field the engine
 * stores but does not act on — what is missing ([notEnforced], shown in the tooltip as a warning).
 */
data class HelpEntry(
    val title: String,
    val text: String,
    val example: String? = null,
    val notEnforced: String? = null,
)

/**
 * Where help wording comes from. UI asks by [HelpKey], never by text, so a translation is one more implementation of
 * this interface (see [withFallback]) and no call site changes. Wording is plain text for now; if a sentence ever needs
 * a number or a name in it, add a `format` step here rather than concatenating at call sites, which breaks word order
 * in other languages.
 */
interface HelpStrings {
    /** BCP 47 tag, informational (`"en"`). */
    val locale: String

    /** `null` means this locale has no wording for [key] yet; callers should go through [withFallback]/[LocalHelpStrings]. */
    fun entryOrNull(key: HelpKey): HelpEntry?
}

/** Keys [this] has no wording for. English must return an empty list (enforced by a test); other locales may not. */
fun HelpStrings.missingKeys(): List<HelpKey> = HelpKey.entries.filter { entryOrNull(it) == null }

/** [this] first, [fallback] for anything it lacks — a half-finished translation shows English instead of nothing. */
fun HelpStrings.withFallback(fallback: HelpStrings): HelpStrings = object : HelpStrings {
    override val locale get() = this@withFallback.locale
    override fun entryOrNull(key: HelpKey) = this@withFallback.entryOrNull(key) ?: fallback.entryOrNull(key)
}

/** The designer's active help language. Swap by providing another [HelpStrings] above the designer root. */
val LocalHelpStrings = staticCompositionLocalOf<HelpStrings> { EnglishHelp }

/** Resolves [key], never throwing: an unknown key degrades to its own name so a gap is visible, not a crash. */
fun HelpStrings.entry(key: HelpKey): HelpEntry = entryOrNull(key) ?: HelpEntry(key.name, "(no help written for ${key.name})")
