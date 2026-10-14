package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.AbsorbPool
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageType
import de.jackbeback.pocketquest.core.model.FeatureId
import de.jackbeback.pocketquest.core.model.ItemId
import de.jackbeback.pocketquest.core.model.StatusId
import de.jackbeback.pocketquest.core.model.StepCondition
import de.jackbeback.pocketquest.core.model.StepRef

/*
 * docs/64 phase 3c / docs/18: the pure model behind the damage-pipeline lane view. No Compose here. The lanes are the
 * engine's fixed order (Handlers.dealDamage, steps 1-8); the view never reorders them, because "ordering is the whole
 * design" (docs/18). Where each [DamageStep] subtype lands must match what the handler actually does with it — a test
 * pins every subtype to a lane so a new step type cannot be added without deciding where it runs.
 */

enum class PipelineLane(val title: String, val blurb: String) {
    Retarget("1 · Retarget", "Changes who is hit: ward, guard, share the pain. Runs first so every later step uses the NEW target's defences."),
    Prevent("2 · Prevent", "Cancels the damage entirely."),
    Convert("3 · Convert", "Changes the damage type. First match wins."),
    Scale("4 · Scale", "Multiplies. Resistance and vulnerability from modifiers apply here too, not only these steps."),
    Reduce("5 · Reduce", "Flat subtraction; every match adds up. After Scale, so armour is not halved by resistance."),
    Absorb("6 · Absorb", "Soaks into a pool (temp HP) before HP, on the already-reduced number."),
    Apply("7 · Apply", "Writes HP and emits DamageTaken / Died. The engine does this; nothing contributes a step here."),
    After("8 · After", "Follow-ups once damage landed: reflect. Never for damage that is itself a reflect."),
}

/** Which lane the engine runs [this] step in. Exhaustive on purpose. */
fun DamageStep.lane(): PipelineLane = when (this) {
    is DamageStep.Retarget, is DamageStep.Split -> PipelineLane.Retarget
    is DamageStep.Prevent -> PipelineLane.Prevent
    is DamageStep.Convert -> PipelineLane.Convert
    is DamageStep.Scale -> PipelineLane.Scale
    is DamageStep.Reduce -> PipelineLane.Reduce
    is DamageStep.Absorb -> PipelineLane.Absorb
    is DamageStep.Reflect -> PipelineLane.After
}

/** Where a step comes from, for the card's footer. [kind] is one of Archetype, Feature, Item, Status. */
data class StepSource(val kind: String, val name: String)

/** A definition that contributes damage steps, and where in the catalog they live. */
enum class OwnerKind(val label: String) { Archetype("Archetype"), Feature("Feature"), Item("Item"), Status("Status") }

data class StepOwner(val kind: OwnerKind, val id: String)

/** [index] is the step's position in its owner's own list, which is what edits address. */
data class StepCard(val id: String, val lane: PipelineLane, val step: DamageStep, val source: StepSource, val owner: StepOwner, val index: Int)

/**
 * What to show. Empty (the default) means every source in the catalog, as an overview; otherwise only what an entity
 * with exactly these sources would collect.
 */
data class PipelineSources(
    val archetype: ArchetypeId? = null,
    val features: Set<FeatureId> = emptySet(),
    val items: Set<ItemId> = emptySet(),
    val statuses: Set<StatusId> = emptySet(),
) {
    val isEmpty: Boolean get() = archetype == null && features.isEmpty() && items.isEmpty() && statuses.isEmpty()
}

/**
 * Cards in the engine's collection order (`collectDamageSteps`): archetype innate, features, equipment, then statuses
 * sorted by id. Equipment slot order cannot be known without an entity, so items appear in catalog order. Within a lane
 * the cards keep that order, which is the order the engine applies them.
 */
fun pipelineCards(catalog: Catalog, sources: PipelineSources = PipelineSources()): List<StepCard> {
    val everything = sources.isEmpty
    val out = mutableListOf<StepCard>()
    fun add(steps: List<DamageStep>, kind: OwnerKind, id: String, name: String) =
        steps.forEachIndexed { i, step -> out += StepCard("${out.size}", step.lane(), step, StepSource(kind.label, name), StepOwner(kind, id), i) }

    catalog.archetypes.values.filter { everything || it.id == sources.archetype }.forEach { add(it.innateDamageSteps, OwnerKind.Archetype, it.id.raw, it.name) }
    catalog.features.values.filter { everything || it.id in sources.features }.forEach { add(it.damageSteps, OwnerKind.Feature, it.id.raw, it.name) }
    catalog.items.values.filter { everything || it.id in sources.items }.forEach { add(it.damageSteps, OwnerKind.Item, it.id.raw, it.name) }
    catalog.statuses.values.filter { everything || it.id in sources.statuses }.sortedBy { it.id.raw }.forEach { add(it.damageSteps, OwnerKind.Status, it.id.raw, it.name) }
    return out
}

fun DamageStep.title(): String = this::class.simpleName.orEmpty()

private fun StepRef.words() = when (this) {
    StepRef.StatusSource -> "whoever applied it"
    StepRef.Attacker -> "the attacker"
    is StepRef.Fixed -> "a fixed entity"
}

private fun StepCondition.words(): String = buildList {
    refWithinTiles?.let { add("if the other is within $it tiles") }
    if (!refMustBeHealthy) add("even if the other is down")
    if (requiresTags.isNotEmpty()) add("only vs ${requiresTags.joinToString("/") { it.name }}")
    if (excludesTags.isNotEmpty()) add("not vs ${excludesTags.joinToString("/") { it.name }}")
    maxPerRound?.let { add("max $it/round (not enforced yet)") }
}.joinToString(", ").let { if (it.isEmpty()) "" else " — $it" }

private fun Float.pct() = "${(this * 100).toInt()}%"

/** One line saying what the step does, for the card body. */
fun DamageStep.summary(): String = when (this) {
    is DamageStep.Retarget -> "Redirect to ${to.words()}${condition.words()}"
    is DamageStep.Split -> "Send ${fraction.pct()} to ${to.words()}${condition.words()}"
    is DamageStep.Prevent -> "Prevent${condition.words()}"
    is DamageStep.Convert -> "${from?.name ?: "Any type"} → ${to.name}"
    is DamageStep.Scale -> "× $factor${onlyType?.let { " (${it.name} only)" }.orEmpty()}"
    is DamageStep.Reduce -> "− $flat${onlyType?.let { " (${it.name} only)" }.orEmpty()}"
    is DamageStep.Absorb -> "Soak into temp HP"
    is DamageStep.Reflect -> "Reflect ${fraction.pct()} back${type?.let { " as ${it.name}" }.orEmpty()}"
}


// ---- editing: pure functions on the catalog; the caller writes the result back ----

/** Every definition that can carry damage steps, in the order the pickers list them. */
fun Catalog.stepOwners(): List<StepOwner> =
    archetypes.keys.map { StepOwner(OwnerKind.Archetype, it.raw) } + features.keys.map { StepOwner(OwnerKind.Feature, it.raw) } +
        items.keys.map { StepOwner(OwnerKind.Item, it.raw) } + statuses.keys.sortedBy { it.raw }.map { StepOwner(OwnerKind.Status, it.raw) }

fun Catalog.nameOf(owner: StepOwner): String = when (owner.kind) {
    OwnerKind.Archetype -> archetypes[ArchetypeId(owner.id)]?.name
    OwnerKind.Feature -> features[FeatureId(owner.id)]?.name
    OwnerKind.Item -> items[ItemId(owner.id)]?.name
    OwnerKind.Status -> statuses[StatusId(owner.id)]?.name
} ?: owner.id

fun Catalog.damageStepsOf(owner: StepOwner): List<DamageStep> = when (owner.kind) {
    OwnerKind.Archetype -> archetypes[ArchetypeId(owner.id)]?.innateDamageSteps
    OwnerKind.Feature -> features[FeatureId(owner.id)]?.damageSteps
    OwnerKind.Item -> items[ItemId(owner.id)]?.damageSteps
    OwnerKind.Status -> statuses[StatusId(owner.id)]?.damageSteps
}.orEmpty()

/** Returns this catalog unchanged if [owner] does not exist (a deleted definition must not be resurrected by a stale edit). */
fun Catalog.withDamageSteps(owner: StepOwner, steps: List<DamageStep>): Catalog = when (owner.kind) {
    OwnerKind.Archetype -> ArchetypeId(owner.id).let { id -> archetypes[id]?.let { copy(archetypes = archetypes + (id to it.copy(innateDamageSteps = steps))) } }
    OwnerKind.Feature -> FeatureId(owner.id).let { id -> features[id]?.let { copy(features = features + (id to it.copy(damageSteps = steps))) } }
    OwnerKind.Item -> ItemId(owner.id).let { id -> items[id]?.let { copy(items = items + (id to it.copy(damageSteps = steps))) } }
    OwnerKind.Status -> StatusId(owner.id).let { id -> statuses[id]?.let { copy(statuses = statuses + (id to it.copy(damageSteps = steps))) } }
} ?: this

fun Catalog.addDamageStep(owner: StepOwner, step: DamageStep): Catalog = withDamageSteps(owner, damageStepsOf(owner) + step)

fun Catalog.replaceDamageStep(owner: StepOwner, index: Int, step: DamageStep): Catalog {
    val steps = damageStepsOf(owner)
    if (index !in steps.indices) return this
    return withDamageSteps(owner, steps.toMutableList().also { it[index] = step })
}

fun Catalog.removeDamageStep(owner: StepOwner, index: Int): Catalog {
    val steps = damageStepsOf(owner)
    if (index !in steps.indices) return this
    return withDamageSteps(owner, steps.filterIndexed { i, _ -> i != index })
}

/** Moves a step one place within its owner's list (order within a lane is the order the engine applies them). No-op at the ends. */
fun Catalog.moveDamageStep(owner: StepOwner, index: Int, delta: Int): Catalog {
    val steps = damageStepsOf(owner)
    val to = index + delta
    if (index !in steps.indices || to !in steps.indices) return this
    return withDamageSteps(owner, steps.toMutableList().also { it.add(to, it.removeAt(index)) })
}

/** The step a freshly added card of [lane] starts as; `null` for Apply, which is the engine's own step and takes none. */
fun defaultStepFor(lane: PipelineLane): DamageStep? = when (lane) {
    PipelineLane.Retarget -> DamageStep.Retarget(StepRef.StatusSource)
    PipelineLane.Prevent -> DamageStep.Prevent()
    PipelineLane.Convert -> DamageStep.Convert(null, DamageType.Force)
    PipelineLane.Scale -> DamageStep.Scale(0.5f)
    PipelineLane.Reduce -> DamageStep.Reduce(1)
    PipelineLane.Absorb -> DamageStep.Absorb(AbsorbPool.TargetTemp)
    PipelineLane.Apply -> null
    PipelineLane.After -> DamageStep.Reflect(0.25f)
}

/** One default step per type, for the editor's type dropdown. */
fun allDefaultSteps(): List<DamageStep> =
    listOf(DamageStep.Retarget(StepRef.StatusSource), DamageStep.Split(StepRef.StatusSource, 0.5f)) + (PipelineLane.entries - PipelineLane.Retarget).mapNotNull { defaultStepFor(it) }

