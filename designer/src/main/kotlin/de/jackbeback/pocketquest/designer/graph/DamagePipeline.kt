package de.jackbeback.pocketquest.designer.graph

import de.jackbeback.pocketquest.core.model.ArchetypeId
import de.jackbeback.pocketquest.core.model.Catalog
import de.jackbeback.pocketquest.core.model.DamageStep
import de.jackbeback.pocketquest.core.model.DamageTag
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

data class StepCard(val id: String, val lane: PipelineLane, val step: DamageStep, val source: StepSource)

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
    fun add(steps: List<DamageStep>, source: StepSource) = steps.forEach { out += StepCard("${out.size}", it.lane(), it, source) }

    catalog.archetypes.values.filter { everything || it.id == sources.archetype }.forEach { add(it.innateDamageSteps, StepSource("Archetype", it.name)) }
    catalog.features.values.filter { everything || it.id in sources.features }.forEach { add(it.damageSteps, StepSource("Feature", it.name)) }
    catalog.items.values.filter { everything || it.id in sources.items }.forEach { add(it.damageSteps, StepSource("Item", it.name)) }
    catalog.statuses.values.filter { everything || it.id in sources.statuses }.sortedBy { it.id.raw }.forEach { add(it.damageSteps, StepSource("Status", it.name)) }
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

/** Every [DamageTag] mentioned in conditions, for filtering later; kept here so the model owns the tag vocabulary. */
@Suppress("unused")
private val allTags = DamageTag.entries
