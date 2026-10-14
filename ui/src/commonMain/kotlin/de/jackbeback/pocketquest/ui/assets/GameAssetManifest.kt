package de.jackbeback.pocketquest.ui.assets

import de.jackbeback.pocketquest.ui.generated.resources.Res
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One entry of assets.json's `props`/`overlays` list — the same shape `:designer`'s own
 * `ManifestAsset` uses, deliberately duplicated rather than shared (see [GameAssetManifest]'s own
 * doc comment) so a rename on one side can't silently break the other's serialization.
 *
 * docs/Knight-rework: [defaultRotationDegrees] is authored in the Designer's Sprites tab and read
 * here at projectile-launch time (`ui.Director.kt`) to correct for art that wasn't drawn pointing
 * right/east — `:designer`'s own copy also carries [tags], which this runtime side has no use for
 * (nothing here filters sprites by tag) and so deliberately omits.
 */
@Serializable
data class ManifestAsset(val id: String, val file: String, val tilesW: Int? = null, val tilesH: Int? = null, val kind: String = "prop", val defaultRotationDegrees: Float = 0f)

@Serializable
internal data class AssetManifestFile(val tile: Int = 64, val props: List<ManifestAsset> = emptyList(), val overlays: List<ManifestAsset> = emptyList())

private val manifestJson = Json { ignoreUnknownKeys = true }

/**
 * The real-gameplay counterpart to `:designer`'s `AssetManifest` — same manifest shape, and as of
 * docs/23-sprite-rendering.md, the exact same physical `assets.json` file too (`:designer` now
 * reads this module's own `composeResources` tree directly via `java.io.File`, rather than a
 * separate repo-root duplicate that had to be kept in sync by hand). This loads it via `:ui`'s own
 * bundled Compose Resources (`Res.readBytes`, works uniformly on Android/iOS/Desktop) instead of
 * `java.io.File`, which only exists on the JVM and can't run on Android/iOS at all — two genuinely
 * different runtimes reading the same source file, so this stays a parallel implementation rather
 * than a shared one (same reasoning as keeping `GameSpriteLoader` separate from `:designer`'s
 * `SpriteLoader`).
 *
 * `Res.readBytes` is suspend, so unlike `:designer`'s eager `by lazy`, this loads once into a
 * nullable cached value the first caller (`rememberGameAssetManifest`) populates.
 */
object GameAssetManifest {
    private var cached: AssetManifestFile? = null

    private suspend fun file(): AssetManifestFile {
        cached?.let { return it }
        val bytes = Res.readBytes("files/normalized/assets.json")
        val parsed = runCatching { manifestJson.decodeFromString<AssetManifestFile>(bytes.decodeToString()) }.getOrDefault(AssetManifestFile())
        cached = parsed
        return parsed
    }

    suspend fun load(): Loaded = Loaded(file())

    /** A snapshot of the parsed manifest — avoids every accessor being its own suspend call. */
    class Loaded internal constructor(private val file: AssetManifestFile) {
        val placeableProps: List<ManifestAsset> = file.props.filter { it.kind == "prop" && it.tilesW != null && it.tilesH != null }
        val floorTextures: List<ManifestAsset> = file.props.filter { it.kind == "floor" }

        fun prop(id: String): ManifestAsset? = file.props.find { it.id == id }
        fun floorTexture(id: String): ManifestAsset? = floorTextures.find { it.id == id }
    }
}
