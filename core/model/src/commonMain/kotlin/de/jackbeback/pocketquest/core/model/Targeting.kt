package de.jackbeback.pocketquest.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TargetMode { SelfOnly, SingleEntity, Point, Direction, Path }

@Serializable
sealed interface Range {
    @Serializable @SerialName("melee") data object Melee : Range
    @Serializable @SerialName("tiles") data class Tiles(val n: Int) : Range
    @Serializable @SerialName("selfRange") data object SelfRange : Range
}

@Serializable
sealed interface Shape {
    @Serializable @SerialName("single") data object Single : Shape
    @Serializable @SerialName("sphere") data class Sphere(val radius: Int) : Shape
    @Serializable @SerialName("cone") data class Cone(val length: Int, val degrees: Int) : Shape
    @Serializable @SerialName("line") data class Line(val length: Int) : Shape
    @Serializable @SerialName("rect") data class Rect(val width: Int, val height: Int) : Shape

    /**
     * A click-authored custom footprint, anchored on the aim tile (like [Sphere]/[Rect]) and rotated
     * toward it in exact 90° steps — never a lossy 45° rotation of a baked tile mask. [cardinal] is
     * authored facing East ((1,0)) and used as-is/rotated for N/E/S/W aims; [diagonal] is authored
     * facing South-East ((1,1)) and used for the four diagonal aims — consecutive directions within
     * each family are always 90° apart, so both only ever need exact integer rotation.
     */
    @Serializable @SerialName("pattern") data class Pattern(val cardinal: Set<GridPos>, val diagonal: Set<GridPos>) : Shape
}

/** All non-null fields must match (AND) — e.g. faction=Enemy + requireAlive=true is "living enemies". */
@Serializable
data class TargetFilter(
    val faction: Faction? = null,
    val requireAlive: Boolean = true,
    val hasStatus: StatusId? = null,
    val excludeSelf: Boolean = false,
)

@Serializable
data class Targeting(
    val mode: TargetMode,
    val range: Range,
    val shape: Shape,
    val filter: TargetFilter = TargetFilter(),
    val requiresLoS: Boolean = true,
    val maxTargets: Int = 1,
    /** Chebyshev-distance floor on legal aim tiles, same metric as [range]'s ceiling — 0 means no minimum (every existing action). */
    val minRange: Int = 0,
)
