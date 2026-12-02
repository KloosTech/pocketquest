package de.jackbeback.pocketquest.ui

/**
 * Switches for developer/UI-test shortcuts (instant battle win/loss). Off unless the host turns it
 * on: the Android app does so only for debuggable builds, so release builds never show them. The
 * buttons they reveal carry stable text ("Debug: Win", "Debug: Lose") for Maestro flows.
 * Not for rules code — `:core` never sees this; the buttons only feed the normal
 * `finishEncounter` path, so the run state they produce is a real post-battle state.
 */
object DebugHooks {
    var enabled: Boolean = false
}
