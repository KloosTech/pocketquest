package de.jackbeback.pocketquest.ui.run

/**
 * In-memory only — no persisted-settings mechanism exists yet (see [SettingsScreen]'s own doc
 * comment). Toggling either off skips just that roll's dice-tumble-and-hold display
 * (`Director.kt`'s `showDiceRoll` beat) to speed up the turn loop — the roll itself, its result,
 * and every other visual (pulse, HIT/MISS or SAVED/FAILED telegraph, damage/heal number) are
 * unaffected.
 */
data class GameplaySettings(
    val attackRollAnimationEnabled: Boolean = true,
    val saveRollAnimationEnabled: Boolean = true,
    // A pure failsafe against a stuck AI turn (a hung/never-resolving beat, or any future
    // one-off bug) leaving the game permanently unplayable — see App.kt's runAiTurns, which wraps
    // each decision-and-animate cycle in a timeout of this length and force-ends the turn if it
    // fires. Not meant to be tuned for pacing; 5s is generous for any real decision+animation.
    val aiTurnTimeoutSeconds: Int = 5,
    /**
     * doc07's `VisualWorld.speed`/`scaled(ms)` — every beat's tween/hold duration divides by this,
     * so it's the one global dial for the whole animation layer (walk, pulse, telegraph, dice tumble,
     * projectile flight, bump, icon-fizzle — every duration in `Director.kt` already goes through
     * `scaled()`, nothing was ever exempt). `1f` is `Director.kt`'s original authored pacing;
     * defaults to `1.5f` since most of the time spent watching combat is repeated small beats, not
     * any single one of them mattering at its original length. Synced into `VisualWorld.speed` by
     * `App.kt`, same "designer/UI setting" as the two toggles above — not itself read by any
     * rules/resolver code.
     */
    val animationSpeed: Float = 1.5f,
)
