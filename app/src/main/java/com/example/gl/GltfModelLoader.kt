package com.example.gl

import android.content.Context
import android.opengl.Matrix
import com.example.model.CarCatalogItem
import com.example.model.CarId
import com.example.model.carById
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

enum class MaterialRole {
    PAINT_PRIMARY,
    GLASS_WINDOW,
    GLASS_TINT_RED,
    GLASS_CLEAR_LENS,
    HEADLIGHT_EMISSIVE,
    HEADLIGHT_REFLECTOR,
    SIGNAL_AMBER,
    BRAKE_RED,
    REAR_LAMP,
    INTERIOR_CABIN,
    TIRE_RUBBER,
    ALLOY_RIM,
    CHROME,
    BLACK_TRIM,
    CALIPER_RED,
    GENERIC
}

data class GltfMaterialSpec(
    val name: String,
    val role: MaterialRole,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val metallic: Float,
    val roughness: Float,
    val isTransparent: Boolean
)

class GltfPrimitiveData(
    val vertexBuffer: FloatBuffer,
    val indexBuffer: IntBuffer,
    val indexCount: Int,
    val materialIndex: Int
)

enum class DoorPart {
    NONE,
    FRONT_LEFT,
    FRONT_RIGHT,
    REAR_LEFT,
    REAR_RIGHT
}

data class GltfMeshData(
    val name: String,
    val doorPart: DoorPart = DoorPart.NONE,
    val primitives: List<GltfPrimitiveData>
)

data class GltfNodeData(
    val index: Int,
    val name: String,
    val localMatrix: FloatArray,
    val meshIndex: Int?,
    val children: List<Int>
)

class GltfSceneAsset(
    val carConfig: CarCatalogItem,
    val meshes: List<GltfMeshData>,
    val nodes: List<GltfNodeData>,
    val rootNodes: List<Int>,
    val materials: List<GltfMaterialSpec>
)

object GltfModelLoader {

    private val json = Json { ignoreUnknownKeys = true }

    private fun assetPath(dir: String, file: String): String =
        if (dir.isBlank()) file else "$dir/$file"

    suspend fun loadFromAssets(
        context: Context,
        car: CarCatalogItem = carById(CarId.GENTRA)
    ): GltfSceneAsset = withContext(Dispatchers.IO) {
        val gltfText = context.assets.open(assetPath(car.assetDir, "scene.gltf"))
            .bufferedReader()
            .use { it.readText() }
        val root = json.decodeFromString(GltfDocument.serializer(), gltfText)

        val binUri = root.buffers.firstOrNull()?.uri ?: "scene.bin"
        val binBytes = context.assets.open(assetPath(car.assetDir, binUri)).use { it.readBytes() }
        val binBuf = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)

        val materials = root.materials.map { classifyMaterial(it, car.id) }.toMutableList()
        val extraMaterialCache = HashMap<String, Int>()

        fun getOrCreateRoleMat(key: String, builder: () -> GltfMaterialSpec): Int {
            return extraMaterialCache.getOrPut(key) {
                materials.add(builder())
                materials.lastIndex
            }
        }

        val meshes = root.meshes.mapIndexed { meshIndex, mesh ->
            val doorPart = if (car.id == CarId.MALIBU) classifyMalibuDoor(meshIndex) else DoorPart.NONE
            val prims = mesh.primitives.mapNotNull { prim ->
                val posAccIdx = prim.attributes["POSITION"] ?: return@mapNotNull null
                val normAccIdx = prim.attributes["NORMAL"]
                val idxAccIdx = prim.indices ?: return@mapNotNull null

                val posAcc = root.accessors[posAccIdx]
                val posBv = root.bufferViews[posAcc.bufferView]
                val posStart = posBv.byteOffset + posAcc.byteOffset
                val posStride = if (posBv.byteStride > 0) posBv.byteStride else 12

                val normAcc = normAccIdx?.let { root.accessors[it] }
                val normBv = normAcc?.let { root.bufferViews[it.bufferView] }
                val normStart = if (normAcc != null && normBv != null) normBv.byteOffset + normAcc.byteOffset else 0
                val normStride = if (normBv != null && normBv.byteStride > 0) normBv.byteStride else 12

                val vertCount = posAcc.count
                val vb = ByteBuffer.allocateDirect(vertCount * 6 * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()

                for (v in 0 until vertCount) {
                    val pOff = posStart + v * posStride
                    vb.put(binBuf.getFloat(pOff))
                    vb.put(binBuf.getFloat(pOff + 4))
                    vb.put(binBuf.getFloat(pOff + 8))

                    if (normAcc != null) {
                        val nOff = normStart + v * normStride
                        vb.put(binBuf.getFloat(nOff))
                        vb.put(binBuf.getFloat(nOff + 4))
                        vb.put(binBuf.getFloat(nOff + 8))
                    } else {
                        vb.put(0f)
                        vb.put(1f)
                        vb.put(0f)
                    }
                }
                vb.position(0)

                val idxAcc = root.accessors[idxAccIdx]
                val idxBv = root.bufferViews[idxAcc.bufferView]
                val idxStart = idxBv.byteOffset + idxAcc.byteOffset
                val idxCount = idxAcc.count

                val ib = ByteBuffer.allocateDirect(idxCount * 4)
                    .order(ByteOrder.nativeOrder())
                    .asIntBuffer()

                when (idxAcc.componentType) {
                    5125 -> {
                        for (i in 0 until idxCount) {
                            ib.put(binBuf.getInt(idxStart + i * 4))
                        }
                    }
                    5123 -> {
                        for (i in 0 until idxCount) {
                            ib.put(binBuf.getShort(idxStart + i * 2).toInt() and 0xFFFF)
                        }
                    }
                    else -> {
                        for (i in 0 until idxCount) {
                            ib.put(binBuf.get(idxStart + i).toInt() and 0xFF)
                        }
                    }
                }
                ib.position(0)

                var matIndex = prim.material ?: 0
                if (car.id == CarId.MALIBU && matIndex in materials.indices) {
                    val baseMatName = materials[matIndex].name
                    val mn = mesh.name
                    matIndex = when {
                        baseMatName == "glass" && (mn.contains("Mesh113") || mn.contains("Mesh114") || mn.contains("Mesh118")) -> {
                            getOrCreateRoleMat("malibu_clear_lens") {
                                GltfMaterialSpec(
                                    name = "${mn}_clear_lens",
                                    role = MaterialRole.GLASS_CLEAR_LENS,
                                    r = 0.88f, g = 0.94f, b = 1.0f, a = 0.28f,
                                    metallic = 0.25f, roughness = 0.06f, isTransparent = true
                                )
                            }
                        }
                        baseMatName == "glass" && (mn.contains("Mesh115") || mn.contains("Mesh111") || mn.contains("Mesh121")) -> {
                            getOrCreateRoleMat("malibu_red_lens") {
                                GltfMaterialSpec(
                                    name = "${mn}_red_lens",
                                    role = MaterialRole.GLASS_TINT_RED,
                                    r = 0.68f, g = 0.04f, b = 0.05f, a = 0.68f,
                                    metallic = 0.22f, roughness = 0.10f, isTransparent = true
                                )
                            }
                        }
                        baseMatName == "chrome_light" && mn.contains("Mesh72") -> {
                            getOrCreateRoleMat("malibu_rear_chrome_lamp") {
                                GltfMaterialSpec(
                                    name = "${mn}_rear_chrome",
                                    role = MaterialRole.CHROME,
                                    r = 0.86f, g = 0.89f, b = 0.93f, a = 1f,
                                    metallic = 0.92f, roughness = 0.14f, isTransparent = false
                                )
                            }
                        }
                        baseMatName == "red_metal" && mn.contains("Mesh64") -> {
                            getOrCreateRoleMat("malibu_interior_accent") {
                                GltfMaterialSpec(
                                    name = "${mn}_interior_accent",
                                    role = MaterialRole.INTERIOR_CABIN,
                                    r = 0.22f, g = 0.05f, b = 0.06f, a = 1f,
                                    metallic = 0.10f, roughness = 0.55f, isTransparent = false
                                )
                            }
                        }
                        else -> matIndex
                    }
                }

                GltfPrimitiveData(
                    vertexBuffer = vb,
                    indexBuffer = ib,
                    indexCount = idxCount,
                    materialIndex = matIndex
                )
            }
            GltfMeshData(name = mesh.name, doorPart = doorPart, primitives = prims)
        }

        val nodes = root.nodes.mapIndexed { index, node ->
            val mat = buildLocalMatrix(node)
            GltfNodeData(
                index = index,
                name = node.name,
                localMatrix = mat,
                meshIndex = node.mesh,
                children = node.children
            )
        }

        val sceneIdx = root.scene.coerceIn(0, (root.scenes.size - 1).coerceAtLeast(0))
        val roots = root.scenes.getOrNull(sceneIdx)?.nodes ?: listOf(0)

        GltfSceneAsset(
            carConfig = car,
            meshes = meshes,
            nodes = nodes,
            rootNodes = roots,
            materials = materials
        )
    }

    private fun classifyMalibuDoor(meshIndex: Int): DoorPart = when (meshIndex) {
        // Left (+X) Front Door (Driver)
        8, 13, 18, 36, 45, 51, 73, 78, 81, 91, 96, 99, 109, 113, 118, 127, 131 -> DoorPart.FRONT_LEFT
        // Right (-X) Front Door (Passenger)
        11, 16, 22, 33, 41, 53, 72, 77, 90, 95, 101, 110, 114, 117, 125, 132 -> DoorPart.FRONT_RIGHT
        // Left (+X) Rear Door
        9, 14, 20, 35, 40, 50, 82, 83, 88, 94, 98, 112, 128, 130 -> DoorPart.REAR_LEFT
        // Right (-X) Rear Door
        10, 15, 21, 34, 42, 49, 84, 85, 89, 92, 100, 111, 126, 129 -> DoorPart.REAR_RIGHT
        else -> DoorPart.NONE
    }

    private fun buildLocalMatrix(node: GltfNode): FloatArray {
        if (node.matrix.size == 16) {
            return FloatArray(16) { i -> node.matrix[i] }
        }
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        if (node.translation.size == 3) {
            Matrix.translateM(m, 0, node.translation[0], node.translation[1], node.translation[2])
        }
        if (node.rotation.size == 4) {
            val qx = node.rotation[0]
            val qy = node.rotation[1]
            val qz = node.rotation[2]
            val qw = node.rotation[3]
            val rotM = floatArrayOf(
                1f - 2f * (qy * qy + qz * qz), 2f * (qx * qy + qz * qw), 2f * (qx * qz - qy * qw), 0f,
                2f * (qx * qy - qz * qw), 1f - 2f * (qx * qx + qz * qz), 2f * (qy * qz + qx * qw), 0f,
                2f * (qx * qz + qy * qw), 2f * (qy * qz - qx * qw), 1f - 2f * (qx * qx + qy * qy), 0f,
                0f, 0f, 0f, 1f
            )
            val tmp = FloatArray(16)
            Matrix.multiplyMM(tmp, 0, m, 0, rotM, 0)
            System.arraycopy(tmp, 0, m, 0, 16)
        }
        if (node.scale.size == 3) {
            Matrix.scaleM(m, 0, node.scale[0], node.scale[1], node.scale[2])
        }
        return m
    }

    private fun classifyMaterial(mat: GltfMaterial, carId: CarId): GltfMaterialSpec {
        return if (carId == CarId.MALIBU) {
            classifyMalibuMaterial(mat)
        } else {
            classifyGentraMaterial(mat)
        }
    }

    private fun classifyMalibuMaterial(mat: GltfMaterial): GltfMaterialSpec {
        val name = mat.name
        val bc = mat.pbrMetallicRoughness?.baseColorFactor
        val isBlend = mat.alphaMode == "BLEND"

        return when (name) {
            "carpaint_mat" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.PAINT_PRIMARY,
                r = 0.08f, g = 0.09f, b = 0.12f, a = 1f,
                metallic = 0.65f, roughness = 0.15f, isTransparent = false
            )
            "glass" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GLASS_WINDOW,
                r = 0.05f, g = 0.08f, b = 0.12f, a = 0.56f,
                metallic = 0.35f, roughness = 0.08f, isTransparent = true
            )
            "glass_norm" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GLASS_CLEAR_LENS,
                r = 0.85f, g = 0.90f, b = 0.96f, a = 0.34f,
                metallic = 0.25f, roughness = 0.08f, isTransparent = true
            )
            "black_glass1" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GENERIC,
                r = 0.03f, g = 0.04f, b = 0.06f, a = 1f,
                metallic = 0.38f, roughness = 0.08f, isTransparent = false
            )
            "light_SQ" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.HEADLIGHT_EMISSIVE,
                r = 0.94f, g = 0.97f, b = 1.0f, a = 1f,
                metallic = 0.2f, roughness = 0.10f, isTransparent = false
            )
            "chrome_light" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.HEADLIGHT_REFLECTOR,
                r = 0.90f, g = 0.93f, b = 0.98f, a = 1f,
                metallic = 0.88f, roughness = 0.14f, isTransparent = false
            )
            "orange" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.SIGNAL_AMBER,
                r = 1.0f, g = 0.52f, b = 0.05f, a = 1f,
                metallic = 0.18f, roughness = 0.20f, isTransparent = false
            )
            "yellow1" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GENERIC,
                r = 0.88f, g = 0.65f, b = 0.12f, a = 1f,
                metallic = 0.72f, roughness = 0.22f, isTransparent = false
            )
            "red_sq", "red_metal" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.BRAKE_RED,
                r = 0.90f, g = 0.07f, b = 0.09f, a = 1f,
                metallic = 0.18f, roughness = 0.18f, isTransparent = false
            )
            "tyre" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.TIRE_RUBBER,
                r = 0.07f, g = 0.075f, b = 0.085f, a = 1f,
                metallic = 0.02f, roughness = 0.85f, isTransparent = false
            )
            "material" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.ALLOY_RIM,
                r = 0.82f, g = 0.85f, b = 0.89f, a = 1f,
                metallic = 0.90f, roughness = 0.18f, isTransparent = false
            )
            "chrome_mat" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.CHROME,
                r = 0.85f, g = 0.88f, b = 0.92f, a = 1f,
                metallic = 0.92f, roughness = 0.14f, isTransparent = false
            )
            "black_P", "plastic_B", "chassis1", "speaker" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.BLACK_TRIM,
                r = 0.07f, g = 0.075f, b = 0.085f, a = 1f,
                metallic = 0.06f, roughness = 0.66f, isTransparent = false
            )
            "cuero_Bei" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.INTERIOR_CABIN,
                r = 0.60f, g = 0.54f, b = 0.38f, a = 1f,
                metallic = 0.04f, roughness = 0.68f, isTransparent = false
            )
            "tela" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.INTERIOR_CABIN,
                r = 0.64f, g = 0.58f, b = 0.42f, a = 1f,
                metallic = 0.02f, roughness = 0.78f, isTransparent = false
            )
            "wood1" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.INTERIOR_CABIN,
                r = 0.28f, g = 0.15f, b = 0.08f, a = 1f,
                metallic = 0.10f, roughness = 0.38f, isTransparent = false
            )
            "interior", "tapete", "seatb", "phong17", "manuf" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.INTERIOR_CABIN,
                r = 0.15f, g = 0.16f, b = 0.19f, a = 1f,
                metallic = 0.05f, roughness = 0.72f, isTransparent = false
            )
            else -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GENERIC,
                r = bc?.getOrNull(0) ?: 0.5f,
                g = bc?.getOrNull(1) ?: 0.5f,
                b = bc?.getOrNull(2) ?: 0.5f,
                a = bc?.getOrNull(3) ?: 1f,
                metallic = mat.pbrMetallicRoughness?.metallicFactor ?: 0.15f,
                roughness = mat.pbrMetallicRoughness?.roughnessFactor ?: 0.45f,
                isTransparent = isBlend
            )
        }
    }

    private fun classifyGentraMaterial(mat: GltfMaterial): GltfMaterialSpec {
        val name = mat.name
        val bc = mat.pbrMetallicRoughness?.baseColorFactor
        val isBlend = mat.alphaMode == "BLEND"

        return when (name) {
            "primary" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.PAINT_PRIMARY,
                r = 0.93f, g = 0.95f, b = 0.97f, a = 1f,
                metallic = 0.25f, roughness = 0.16f, isTransparent = false
            )
            "glass.004", "glass.003", "chassis.0" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GLASS_WINDOW,
                r = 0.05f, g = 0.08f, b = 0.12f, a = 0.56f,
                metallic = 0.35f, roughness = 0.08f, isTransparent = true
            )
            "glass" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GLASS_TINT_RED,
                r = 0.65f, g = 0.04f, b = 0.05f, a = 0.72f,
                metallic = 0.2f, roughness = 0.12f, isTransparent = true
            )
            "glass.001", "glass.002" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GLASS_CLEAR_LENS,
                r = 0.85f, g = 0.92f, b = 0.98f, a = 0.42f,
                metallic = 0.25f, roughness = 0.08f, isTransparent = true
            )
            "Faralar_on.0" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.HEADLIGHT_EMISSIVE,
                r = 0.94f, g = 0.97f, b = 1.0f, a = 1f,
                metallic = 0.2f, roughness = 0.10f, isTransparent = false
            )
            "right_front_light" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.HEADLIGHT_REFLECTOR,
                r = 0.88f, g = 0.91f, b = 0.95f, a = 1f,
                metallic = 0.85f, roughness = 0.15f, isTransparent = false
            )
            "povorotnikler.0", "povorotnikler.1", "povo.2" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.SIGNAL_AMBER,
                r = 1.0f, g = 0.55f, b = 0.05f, a = 1f,
                metallic = 0.15f, roughness = 0.22f, isTransparent = false
            )
            "arxa_stop.0" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.BRAKE_RED,
                r = 0.92f, g = 0.07f, b = 0.09f, a = 1f,
                metallic = 0.15f, roughness = 0.20f, isTransparent = false
            )
            "right_rear_light" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.REAR_LAMP,
                r = 0.96f, g = 0.22f, b = 0.05f, a = 1f,
                metallic = 0.15f, roughness = 0.22f, isTransparent = false
            )
            "unnamed.002", "unnamed.004", "unnamed.006", "unnamed.0" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.TIRE_RUBBER,
                r = 0.07f, g = 0.075f, b = 0.085f, a = 1f,
                metallic = 0.02f, roughness = 0.85f, isTransparent = false
            )
            "unnamed.003", "unnamed.005", "unnamed.007", "unnamed.1" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.ALLOY_RIM,
                r = 0.82f, g = 0.85f, b = 0.89f, a = 1f,
                metallic = 0.90f, roughness = 0.18f, isTransparent = false
            )
            "chassis.3", "chassis.10" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.CHROME,
                r = 0.84f, g = 0.87f, b = 0.91f, a = 1f,
                metallic = 0.92f, roughness = 0.14f, isTransparent = false
            )
            "chassis.5", "chassis.9", "boot.2", "bumper_r.3", "bumper_r.4", "door_lf_ok.7" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.BLACK_TRIM,
                r = 0.07f, g = 0.075f, b = 0.085f, a = 1f,
                metallic = 0.06f, roughness = 0.68f, isTransparent = false
            )
            "chassis.4", "salon.4", "chassis.7", "chassis.11", "chassis.12" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.INTERIOR_CABIN,
                r = if (name == "chassis.12") 0.45f else 0.17f,
                g = if (name == "chassis.12") 0.47f else 0.18f,
                b = if (name == "chassis.12") 0.50f else 0.21f,
                a = 1f,
                metallic = 0.06f, roughness = 0.72f, isTransparent = false
            )
            "chassis.6", "chassis.8", "door_lf_ok.6" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.CHROME,
                r = 0.58f, g = 0.61f, b = 0.65f, a = 1f,
                metallic = 0.75f, roughness = 0.28f, isTransparent = false
            )
            "chassis.2" -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.CALIPER_RED,
                r = 0.86f, g = 0.10f, b = 0.12f, a = 1f,
                metallic = 0.3f, roughness = 0.35f, isTransparent = false
            )
            else -> GltfMaterialSpec(
                name = name,
                role = MaterialRole.GENERIC,
                r = bc?.getOrNull(0) ?: 0.5f,
                g = bc?.getOrNull(1) ?: 0.5f,
                b = bc?.getOrNull(2) ?: 0.5f,
                a = bc?.getOrNull(3) ?: 1f,
                metallic = mat.pbrMetallicRoughness?.metallicFactor ?: 0.15f,
                roughness = mat.pbrMetallicRoughness?.roughnessFactor ?: 0.45f,
                isTransparent = isBlend
            )
        }
    }

    @Serializable
    private data class GltfDocument(
        val scene: Int = 0,
        val scenes: List<GltfScene> = emptyList(),
        val nodes: List<GltfNode> = emptyList(),
        val meshes: List<GltfMesh> = emptyList(),
        val accessors: List<GltfAccessor> = emptyList(),
        val bufferViews: List<GltfBufferView> = emptyList(),
        val buffers: List<GltfBuffer> = emptyList(),
        val materials: List<GltfMaterial> = emptyList()
    )

    @Serializable
    private data class GltfScene(val nodes: List<Int> = emptyList())

    @Serializable
    private data class GltfNode(
        val name: String = "",
        val mesh: Int? = null,
        val children: List<Int> = emptyList(),
        val matrix: List<Float> = emptyList(),
        val translation: List<Float> = emptyList(),
        val rotation: List<Float> = emptyList(),
        val scale: List<Float> = emptyList()
    )

    @Serializable
    private data class GltfMesh(
        val name: String = "",
        val primitives: List<GltfPrimitive> = emptyList()
    )

    @Serializable
    private data class GltfPrimitive(
        val attributes: Map<String, Int> = emptyMap(),
        val indices: Int? = null,
        val material: Int? = null
    )

    @Serializable
    private data class GltfAccessor(
        val bufferView: Int = 0,
        val byteOffset: Int = 0,
        val componentType: Int = 5126,
        val count: Int = 0,
        val type: String = ""
    )

    @Serializable
    private data class GltfBufferView(
        val buffer: Int = 0,
        val byteOffset: Int = 0,
        val byteLength: Int = 0,
        val byteStride: Int = 0
    )

    @Serializable
    private data class GltfBuffer(
        val byteLength: Int = 0,
        val uri: String = ""
    )

    @Serializable
    private data class GltfMaterial(
        val name: String = "",
        val alphaMode: String? = null,
        val pbrMetallicRoughness: GltfPbr? = null
    )

    @Serializable
    private data class GltfPbr(
        val baseColorFactor: List<Float>? = null,
        val metallicFactor: Float? = null,
        val roughnessFactor: Float? = null
    )
}
