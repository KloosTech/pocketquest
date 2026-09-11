# 62 — Effect cause trace (battle log attribution)

## Problem

The battle log can't answer "why did this happen" — only "what happened."
`Bleeder takes 2 piercing damage.` gives no way to tell a Quick Jabs hit apart
from a Bleeding tick apart from a reflected thorn. Debugging a status/action
interaction today means reading the resolver's raw `emitted` event list (or
adding a breakpoint), not the log a player or designer actually looks at.

## Current state (as found)

- `Effect.DealDamage` already carries `source: EntityId? = null`, but it's
  dropped the instant it becomes `GameEvent.DamageTaken` — that event has no
  source/cause field at all (`Handlers.kt`'s `dealDamage()`, the
  `events += GameEvent.DamageTaken(finalTarget.id, remaining, type)` line).
- Only `rollAttack()` reliably sets `Effect.DealDamage.source` (to the
  attacker). The generic `EffectTemplate.DealDamage.instantiate()` path —
  every status tick (`onTurnStart`/`onMoved`/`onDeath`/`onHitByAttack`) and
  every non-attack-roll spell effect — never sets it. That's the majority of
  damage in the game having zero attribution today.
- `GameEvent.StatusApplied` has no source field at all — no way to log "who
  applied this status," ever.
- `GameEvent.Healed` already carries `source: EntityId?` and the log already
  renders it (`"heals 4 HP by Hero"`) — the one place this problem doesn't
  exist yet, and the pattern this doc generalizes.

## Decided with the user before implementation

- **Scope**: damage, heal, *and* status-application all get a cause label,
  not damage alone — "why did this entity gain Guard" is worth the same
  trace as "why did this entity take damage."
- **Log format**: the cause suffix is always shown on a `DamageTaken` line,
  even when an `AttackRolled` line right above it already named the
  attacker. Mildly redundant right after an attack roll, but consistent —
  never a line that makes you guess.
- **Status-tick detail**: shows both the status name *and* who originally
  applied it (`"Bleeding, applied by Hero"`), not just the status name —
  "who put this on them" is usually exactly what's being traced.

**Non-goal for v1**: Reflect/Split don't get their own new cause. Split
propagates the parent's cause unchanged (it's still "the same damage,
divided"); Reflect also keeps the pre-reflect cause unchanged rather than
inventing a `FromReflect` wrapper — attributing reflected damage to whichever
status/modifier caused the reflection would need plumbing the pipeline
doesn't currently expose at that step, and isn't the case the user is
actually trying to debug. Revisit if it comes up.

## Model (`core/model`)

New file, `EffectCause.kt`:

```kotlin
@Serializable
sealed interface EffectCause {
    /** An action a specific entity cast — the normal case (attacks, spells, reactions). [entityId] is the caster; null only for a synthetic/no-caster action, which shouldn't really occur. */
    @Serializable @SerialName("action")
    data class FromAction(val actionId: ActionId, val entityId: EntityId? = null) : EffectCause

    /** A status's own hook (onTurnStart/onMoved/onDeath/onHitByAttack) ticking on its bearer. [bearerId] is who's carrying the status (== the tick's own target, but explicit rather than re-derived); [sourceId] is whoever originally applied it, if known. */
    @Serializable @SerialName("status")
    data class FromStatus(val statusId: StatusId, val bearerId: EntityId, val sourceId: EntityId? = null) : EffectCause

    /** docs/36-map-triggers.md's one-shot map triggers — rarely deals damage/heals/statuses today, included for completeness since the mechanism is already generic. */
    @Serializable @SerialName("mapTrigger")
    data class FromMapTrigger(val triggerId: TriggerId) : EffectCause

    /** No cause was threaded through this particular instantiate() call yet, or the effect was hand-constructed by a handler outside the template pipeline entirely. Log falls back to today's plain phrasing — never a crash, never "null" printed. */
    @Serializable @SerialName("unknown")
    data object Unknown : EffectCause
}
```

Three existing `Effect` cases each get a new field, additive and defaulted
(`Unknown`) so no existing call site or serialized state breaks:

- `Effect.DealDamage.cause: EffectCause = EffectCause.Unknown`
- `Effect.Heal.cause: EffectCause = EffectCause.Unknown`
- `Effect.ApplyStatus.cause: EffectCause = EffectCause.Unknown`

`Effect.RollAttack` also gets `cause: EffectCause = EffectCause.Unknown` —
it doesn't itself produce a `DamageTaken`, but its handler spawns the
`DealDamage` that does, and needs somewhere to carry the cause across that
hop. The existing `hits`-driven self-continuation (`effect.copy(hits =
hits - 1)`) carries `cause` along automatically since it's a plain data
class copy — no extra wiring needed there.

Matching `GameEvent` fields, same default:

- `GameEvent.DamageTaken.cause: EffectCause = EffectCause.Unknown`
- `GameEvent.Healed.cause: EffectCause = EffectCause.Unknown` (alongside the
  existing `source: EntityId?`, which stays — `cause` is additive, not a
  replacement)
- `GameEvent.StatusApplied.cause: EffectCause = EffectCause.Unknown` (this
  event has no source concept today at all — this is its first)

## Threading (`core/rules`)

`EffectTemplate.instantiate()` gets one new parameter:

```kotlin
fun EffectTemplate.instantiate(state: GameState, ctx: ActionCtx, cat: Catalog, shape: Shape? = null, cause: EffectCause = EffectCause.Unknown): List<Effect>
```

Every recursive call already inside `instantiate()` (`RollSave.onSuccess`/
`onFail`, `Push.onWallHit`) passes `cause` straight through unchanged — a
save's pass/fail branch and a push's wall-hit branch share the same root
cause as whatever spawned the save/push in the first place.

`DealDamage`/`Heal`/`ApplyStatus`/`RollAttack`'s own branches thread it into
the constructed `Effect`:

```kotlin
is EffectTemplate.DealDamage ->
    resolveRef(target, ctx, state).map { Effect.DealDamage(it, amount + perStack * stackCount(state, ctx, stacksOf), damageType, tags = tags, cause = cause) }
```
(same shape for `Heal`/`ApplyStatus`/`RollAttack` — each just adds `cause =
cause` to its existing constructor call.)

Every top-level call site of `instantiate()` supplies a real cause instead of
relying on the default:

| Call site | Cause supplied |
| --- | --- |
| `Perform.kt:53` — casting an action | `EffectCause.FromAction(def.id, ctx.caster)` |
| `Handlers.kt` `acceptReaction()` (~787) — a reaction firing | `EffectCause.FromAction(actionId, who)` |
| `Handlers.kt` `statusTickEffects()` (~413) — shared onMoved/onDeath/onHitByAttack | `EffectCause.FromStatus(status.def, bearerId = entityId, sourceId = status.sourceId)`, built per-status inside the existing `entity.statuses.flatMap` |
| `Handlers.kt` `endTurn()`'s onTurnStart tick (~976) | Same shape: `EffectCause.FromStatus(status.def, bearerId = nextActiveId, sourceId = status.sourceId)` |
| `Triggers.kt:33` — a map trigger firing | `EffectCause.FromMapTrigger(trigger.id)` |

`rollAttack()`'s own directly-constructed `Effect.DealDamage` (it doesn't go
through `instantiate()` — see `Handlers.kt:683`) copies the cause off the
`RollAttack` effect it's resolving: `Effect.DealDamage(effect.target, ...,
source = effect.attacker, cause = effect.cause, tags = tags)`. The
`onHitByAttack` tick spawned right alongside it (`statusTickEffects(...) {
it.onHitByAttack }`) gets its own, separate `FromStatus` cause the same way
every other status-tick call does — so a Quick Jabs hit and the Bleeding tick
it provokes show up in the log as two lines with two different causes, which
is the whole point.

`dealDamage()`'s handler (where `DamageTaken` is actually emitted) stops
dropping the field:

```kotlin
events += GameEvent.DamageTaken(finalTarget.id, remaining, type, cause = effect.cause)
```

Same pattern for wherever `Heal`/`ApplyStatus` currently construct their
`Healed`/`StatusApplied` events — pass `effect.cause`/`effect.sourceId`
through instead of leaving the event's new field at its default.

Split (`Handlers.kt` ~278) already propagates `source = effect.source`;
add `cause = effect.cause` alongside it, same treatment. Reflect (~378)
already overrides `source`; per the non-goal above it leaves `cause`
untouched (copies it through as-is).

## Battle log (`:ui`)

`CombatLog.kt` gets one new private helper, alongside the existing `nameOf`:

```kotlin
private fun GameState.causeSuffix(cause: EffectCause, cat: Catalog): String {
    fun name(id: EntityId) = nameOf(id, cat)
    return when (cause) {
        is EffectCause.FromAction -> {
            val by = cause.entityId?.let { ", by ${name(it)}" } ?: ""
            " (${cat.actionDef(cause.actionId).name}$by)"
        }
        is EffectCause.FromStatus -> {
            val by = cause.sourceId?.takeIf { it != cause.bearerId }?.let { ", applied by ${name(it)}" } ?: ""
            " (${cat.statusDef(cause.statusId).name}$by)"
        }
        is EffectCause.FromMapTrigger -> " (map trigger)"
        EffectCause.Unknown -> ""
    }
}
```

`DamageTaken`/`Healed`/`StatusApplied` each append it:

```kotlin
is GameEvent.DamageTaken -> LogEntry("${name(event.target)} takes ${event.amount} ${event.damageType.name.lowercase()} damage${state.causeSuffix(event.cause, cat)}.", LogCategory.Damage)
```

Example lines this produces:

- `Bleeder takes 6 slashing damage (Quick Jabs, by Hero).`
- `Bleeder takes 2 piercing damage (Bleeding, applied by Hero).`
- `Hero heals 4 HP (Second Wind, by Hero).`
- `Goblin gains Bleeding ×4 (Poke, by Hero).`

`Healed`'s existing `by ${name(it)}` phrasing stays as a fallback only for
the (now rare) case `cause` is still `Unknown` but `source` isn't — every
real call site above supplies both, so in practice the two never disagree.

## Non-goals

- No new UI surface (no expandable log entry, no hover tooltip, no
  structured "trace" panel) — this is plain-text log-line enrichment only,
  same rendering mechanism the log already uses.
- `Effect.Push`/`Effect.MoveAlong`/`Effect.RemoveStatus`/etc. don't get a
  `cause` field — nothing in the log currently narrates them without an
  actor already named in the sentence (`"X pushes Y"` already says X).
- Reflect/Split don't get their own distinct cause (see "Decided with the
  user" above).
- `EffectCause` isn't retroactively backfilled onto anything already in
  flight — old in-progress resolver stacks (if any ever cross a save
  boundary, which today's synchronous per-`perform()` resolution never does)
  just default to `Unknown`, same as any other newly-added defaulted field.

## Test plan

- `core/rules/.../resolver/RollEffectTest.kt` / `StatusHooksTest.kt`: extend
  a couple of existing cases (or add new ones) asserting the spawned
  `Effect.DealDamage`/`GameEvent.DamageTaken` carries the expected
  `EffectCause.FromAction`/`FromStatus`, mirroring how `source` is already
  asserted there.
- A new `core/rules/.../action/EffectTemplateInstantiateTest.kt` case (or
  extend an existing one, if it exists) confirming `cause` survives a
  nested `RollSave.onFail`/`Push.onWallHit` instantiate() call unchanged.
- A new `ui/.../CombatLogTest.kt` (none exists yet) covering `causeSuffix`'s
  four branches directly — cheapest place to pin the exact log phrasing
  without going through the whole resolver.
