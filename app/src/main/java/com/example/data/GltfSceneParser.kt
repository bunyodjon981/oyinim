package com.example.data

import android.content.Context
import com.example.model.GltfMaterialItem
import com.example.model.GltfSceneSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

class GltfSceneParser(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private fun assetPath(dir: String, file: String): String =
        if (dir.isBlank()) file else "$dir/$file"

    suspend fun loadSceneSummary(car: com.example.model.CarCatalogItem): GltfSceneSummary = withContext(Dispatchers.IO) {
        val rawGltf = context.assets.open(assetPath(car.assetDir, "scene.gltf"))
            .bufferedReader()
            .use { it.readText() }
        val licenseText = runCatching {
            context.assets.open(assetPath(car.assetDir, "license.txt"))
                .bufferedReader()
                .use { it.readText().trim() }
        }.getOrDefault("CC-BY-4.0 — ${car.displayName}")

        val doc = json.decodeFromString(GltfRoot.serializer(), rawGltf)
        val buffer = doc.buffers.firstOrNull()
        val bufferUri = buffer?.uri ?: "scene.bin"
        val binaryPresent = runCatching {
            context.assets.open(assetPath(car.assetDir, bufferUri)).use { true }
        }.getOrDefault(false)

        val vertexCount = doc.accessors
            .filter { it.type == "VEC3" && it.componentType == 5126 }
            .filterIndexed { index, _ -> index % 2 == 0 }
            .sumOf { it.count.toLong() }

        val indexCount = doc.accessors
            .filter { it.type == "SCALAR" }
            .sumOf { it.count.toLong() }

        val parsedMaterials = doc.materials.map { mat ->
            val factor = mat.pbrMetallicRoughness?.baseColorFactor
            val hex = if (factor != null && factor.size >= 3) {
                val r = (factor[0].coerceIn(0f, 1f) * 255f).roundToInt()
                val g = (factor[1].coerceIn(0f, 1f) * 255f).roundToInt()
                val b = (factor[2].coerceIn(0f, 1f) * 255f).roundToInt()
                String.format("#%02X%02X%02X", r, g, b)
            } else {
                "#CCCCCC"
            }
            GltfMaterialItem(
                name = mat.name.ifBlank { "Unnamed" },
                baseColorHex = hex,
                alphaMode = mat.alphaMode ?: "OPAQUE"
            )
        }

        val interestingParts = doc.nodes
            .mapNotNull { it.name.takeIf { name -> name.isNotBlank() } }
            .filter { name ->
                !name.contains("_0") && !name.startsWith("unnamed")
            }
            .distinct()

        GltfSceneSummary(
            carName = car.displayName,
            gltfVersion = doc.asset?.version ?: "2.0",
            generator = doc.asset?.generator ?: "Khronos glTF 2.0",
            bufferUri = assetPath(car.assetDir, bufferUri),
            bufferByteLength = buffer?.byteLength ?: 0L,
            binaryPresentInAssets = binaryPresent,
            meshCount = doc.meshes.size,
            nodeCount = doc.nodes.size,
            materialCount = doc.materials.size,
            totalVertices = vertexCount,
            totalIndices = indexCount,
            topLevelParts = interestingParts,
            materials = parsedMaterials,
            licenseText = licenseText
        )
    }

    @Serializable
    private data class GltfRoot(
        val asset: GltfAsset? = null,
        val accessors: List<GltfAccessor> = emptyList(),
        val buffers: List<GltfBuffer> = emptyList(),
        val materials: List<GltfMaterial> = emptyList(),
        val meshes: List<GltfMesh> = emptyList(),
        val nodes: List<GltfNode> = emptyList()
    )

    @Serializable
    private data class GltfAsset(
        val version: String = "2.0",
        val generator: String = ""
    )

    @Serializable
    private data class GltfAccessor(
        val componentType: Int = 0,
        val count: Int = 0,
        val type: String = ""
    )

    @Serializable
    private data class GltfBuffer(
        val byteLength: Long = 0L,
        val uri: String = ""
    )

    @Serializable
    private data class GltfMaterial(
        val name: String = "",
        val alphaMode: String? = null,
        val pbrMetallicRoughness: PbrMetallicRoughness? = null
    )

    @Serializable
    private data class PbrMetallicRoughness(
        val baseColorFactor: List<Float>? = null
    )

    @Serializable
    private data class GltfMesh(
        val name: String = ""
    )

    @Serializable
    private data class GltfNode(
        val name: String = ""
    )
}
