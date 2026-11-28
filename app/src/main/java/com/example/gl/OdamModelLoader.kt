package com.example.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

class OdamPrimitiveData(
    val vertexBuffer: FloatBuffer,
    val indexBuffer: IntBuffer,
    val indexCount: Int,
    val textureIndex: Int
)

data class OdamNodeData(
    val index: Int,
    val name: String,
    val localMatrix: FloatArray,
    val restWorldMatrix: FloatArray,
    val children: List<Int>
)

data class OdamBoneRefs(
    val pelvis: Int,
    val spine1: Int,
    val spine2: Int,
    val head: Int,
    val upperArmL: Int,
    val lowerArmL: Int,
    val upperArmR: Int,
    val lowerArmR: Int,
    val thighL: Int,
    val calfL: Int,
    val footL: Int,
    val thighR: Int,
    val calfR: Int,
    val footR: Int
)

class OdamSceneAsset(
    val primitives: List<OdamPrimitiveData>,
    val bitmaps: List<Bitmap>,
    val nodes: List<OdamNodeData>,
    val rootNode: Int,
    val jointNodeIndices: IntArray,
    val inverseBindMatrices: FloatArray,
    val bones: OdamBoneRefs
)

object OdamModelLoader {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadFromAssets(context: Context): OdamSceneAsset = withContext(Dispatchers.IO) {
        val gltfText = context.assets.open("odam/scene.gltf").bufferedReader().use { it.readText() }
        val root = json.decodeFromString(OdamGltfDoc.serializer(), gltfText)

        val binUri = root.buffers.firstOrNull()?.uri ?: "scene.bin"
        val binBytes = context.assets.open("odam/$binUri").use { it.readBytes() }
        val binBuf = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)

        // Load image bitmaps referenced by textures
        val bitmaps = root.images.map { img ->
            context.assets.open("odam/${img.uri}").use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }

        // Map each material to its image bitmap index (emissiveTexture -> texture -> source image)
        val materialToBitmapIndex = root.materials.map { mat ->
            val texIdx = mat.emissiveTexture?.index
                ?: mat.pbrMetallicRoughness?.baseColorTexture?.index
            if (texIdx != null && texIdx in root.textures.indices) {
                root.textures[texIdx].source
            } else {
                -1
            }
        }

        val primitives = ArrayList<OdamPrimitiveData>()
        for (mesh in root.meshes) {
            for (prim in mesh.primitives) {
                val posIdx = prim.attributes["POSITION"] ?: continue
                val normIdx = prim.attributes["NORMAL"]
                val uvIdx = prim.attributes["TEXCOORD_0"]
                val jointsIdx = prim.attributes["JOINTS_0"]
                val weightsIdx = prim.attributes["WEIGHTS_0"]
                val idxAccIdx = prim.indices ?: continue

                val posAcc = root.accessors[posIdx]
                val posBv = root.bufferViews[posAcc.bufferView]
                val posStart = posBv.byteOffset + posAcc.byteOffset
                val posStride = if (posBv.byteStride > 0) posBv.byteStride else 12

                val normAcc = normIdx?.let { root.accessors[it] }
                val normBv = normAcc?.let { root.bufferViews[it.bufferView] }
                val normStart = if (normAcc != null && normBv != null) normBv.byteOffset + normAcc.byteOffset else 0
                val normStride = if (normBv != null && normBv.byteStride > 0) normBv.byteStride else 12

                val uvAcc = uvIdx?.let { root.accessors[it] }
                val uvBv = uvAcc?.let { root.bufferViews[it.bufferView] }
                val uvStart = if (uvAcc != null && uvBv != null) uvBv.byteOffset + uvAcc.byteOffset else 0
                val uvStride = if (uvBv != null && uvBv.byteStride > 0) uvBv.byteStride else 8

                val jAcc = jointsIdx?.let { root.accessors[it] }
                val jBv = jAcc?.let { root.bufferViews[it.bufferView] }
                val jStart = if (jAcc != null && jBv != null) jBv.byteOffset + jAcc.byteOffset else 0
                val jDefaultStride = if (jAcc?.componentType == 5123) 8 else 4
                val jStride = if (jBv != null && jBv.byteStride > 0) jBv.byteStride else jDefaultStride

                val wAcc = weightsIdx?.let { root.accessors[it] }
                val wBv = wAcc?.let { root.bufferViews[it.bufferView] }
                val wStart = if (wAcc != null && wBv != null) wBv.byteOffset + wAcc.byteOffset else 0
                val wStride = if (wBv != null && wBv.byteStride > 0) wBv.byteStride else 16

                val vertCount = posAcc.count
                // Stride = 16 floats = 64 bytes (pos3, norm3, uv2, joints4, weights4)
                val vb = ByteBuffer.allocateDirect(vertCount * 16 * 4)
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
                        vb.put(0f); vb.put(1f); vb.put(0f)
                    }

                    if (uvAcc != null) {
                        val uOff = uvStart + v * uvStride
                        vb.put(binBuf.getFloat(uOff))
                        vb.put(binBuf.getFloat(uOff + 4))
                    } else {
                        vb.put(0f); vb.put(0f)
                    }

                    if (jAcc != null) {
                        val jo = jStart + v * jStride
                        if (jAcc.componentType == 5123) {
                            vb.put((binBuf.getShort(jo).toInt() and 0xFFFF).toFloat())
                            vb.put((binBuf.getShort(jo + 2).toInt() and 0xFFFF).toFloat())
                            vb.put((binBuf.getShort(jo + 4).toInt() and 0xFFFF).toFloat())
                            vb.put((binBuf.getShort(jo + 6).toInt() and 0xFFFF).toFloat())
                        } else {
                            vb.put((binBuf.get(jo).toInt() and 0xFF).toFloat())
                            vb.put((binBuf.get(jo + 1).toInt() and 0xFF).toFloat())
                            vb.put((binBuf.get(jo + 2).toInt() and 0xFF).toFloat())
                            vb.put((binBuf.get(jo + 3).toInt() and 0xFF).toFloat())
                        }
                    } else {
                        vb.put(0f); vb.put(0f); vb.put(0f); vb.put(0f)
                    }

                    if (wAcc != null) {
                        val wo = wStart + v * wStride
                        vb.put(binBuf.getFloat(wo))
                        vb.put(binBuf.getFloat(wo + 4))
                        vb.put(binBuf.getFloat(wo + 8))
                        vb.put(binBuf.getFloat(wo + 12))
                    } else {
                        vb.put(1f); vb.put(0f); vb.put(0f); vb.put(0f)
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
                    5125 -> for (i in 0 until idxCount) ib.put(binBuf.getInt(idxStart + i * 4))
                    5123 -> for (i in 0 until idxCount) ib.put(binBuf.getShort(idxStart + i * 2).toInt() and 0xFFFF)
                    else -> for (i in 0 until idxCount) ib.put(binBuf.get(idxStart + i).toInt() and 0xFF)
                }
                ib.position(0)

                val matIdx = prim.material ?: 0
                val texBmpIdx = materialToBitmapIndex.getOrElse(matIdx) { -1 }
                primitives.add(OdamPrimitiveData(vb, ib, idxCount, texBmpIdx))
            }
        }

        val localMatrices = root.nodes.map { buildLocalMatrix(it) }
        val restWorldMatrices = Array(root.nodes.size) { FloatArray(16) }
        val rootNode = root.scenes.firstOrNull()?.nodes?.firstOrNull() ?: 0

        fun computeRestWorld(nodeIdx: Int, parentWorld: FloatArray) {
            Matrix.multiplyMM(restWorldMatrices[nodeIdx], 0, parentWorld, 0, localMatrices[nodeIdx], 0)
            for (child in root.nodes[nodeIdx].children) {
                computeRestWorld(child, restWorldMatrices[nodeIdx])
            }
        }

        val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        computeRestWorld(rootNode, identity)

        val nodes = root.nodes.mapIndexed { idx, n ->
            OdamNodeData(
                index = idx,
                name = n.name,
                localMatrix = localMatrices[idx],
                restWorldMatrix = restWorldMatrices[idx],
                children = n.children
            )
        }

        val skin = root.skins.first()
        val jointNodeIndices = skin.joints.toIntArray()
        val ibmAcc = root.accessors[skin.inverseBindMatrices]
        val ibmBv = root.bufferViews[ibmAcc.bufferView]
        val ibmStart = ibmBv.byteOffset + ibmAcc.byteOffset
        val ibmFloats = FloatArray(jointNodeIndices.size * 16)
        for (i in ibmFloats.indices) {
            ibmFloats[i] = binBuf.getFloat(ibmStart + i * 4)
        }

        fun findNode(prefix: String): Int =
            nodes.firstOrNull { it.name.startsWith(prefix) }?.index ?: -1

        val bones = OdamBoneRefs(
            pelvis = findNode("pelvis_08"),
            spine1 = findNode("spine_01_09"),
            spine2 = findNode("spine_02_010"),
            head = findNode("head_0116"),
            upperArmL = findNode("upperarm_l_015"),
            lowerArmL = findNode("lowerarm_l_016"),
            upperArmR = findNode("upperarm_r_065"),
            lowerArmR = findNode("lowerarm_r_066"),
            thighL = findNode("thigh_l_0251"),
            calfL = findNode("calf_l_0252"),
            footL = findNode("foot_l_0262"),
            thighR = findNode("thigh_r_0278"),
            calfR = findNode("calf_r_0279"),
            footR = findNode("foot_r_0268")
        )

        OdamSceneAsset(
            primitives = primitives,
            bitmaps = bitmaps,
            nodes = nodes,
            rootNode = rootNode,
            jointNodeIndices = jointNodeIndices,
            inverseBindMatrices = ibmFloats,
            bones = bones
        )
    }

    private fun buildLocalMatrix(node: OdamNode): FloatArray {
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

    @Serializable
    private data class OdamGltfDoc(
        val scenes: List<OdamScene> = emptyList(),
        val nodes: List<OdamNode> = emptyList(),
        val meshes: List<OdamMesh> = emptyList(),
        val skins: List<OdamSkin> = emptyList(),
        val accessors: List<OdamAccessor> = emptyList(),
        val bufferViews: List<OdamBufferView> = emptyList(),
        val buffers: List<OdamBuffer> = emptyList(),
        val materials: List<OdamMaterial> = emptyList(),
        val textures: List<OdamTexture> = emptyList(),
        val images: List<OdamImage> = emptyList()
    )

    @Serializable
    private data class OdamScene(val nodes: List<Int> = emptyList())

    @Serializable
    private data class OdamNode(
        val name: String = "",
        val children: List<Int> = emptyList(),
        val matrix: List<Float> = emptyList(),
        val translation: List<Float> = emptyList(),
        val rotation: List<Float> = emptyList(),
        val scale: List<Float> = emptyList()
    )

    @Serializable
    private data class OdamMesh(
        val name: String = "",
        val primitives: List<OdamPrimitive> = emptyList()
    )

    @Serializable
    private data class OdamPrimitive(
        val attributes: Map<String, Int> = emptyMap(),
        val indices: Int? = null,
        val material: Int? = null
    )

    @Serializable
    private data class OdamSkin(
        val joints: List<Int> = emptyList(),
        val inverseBindMatrices: Int = 0
    )

    @Serializable
    private data class OdamAccessor(
        val bufferView: Int = 0,
        val byteOffset: Int = 0,
        val componentType: Int = 5126,
        val count: Int = 0
    )

    @Serializable
    private data class OdamBufferView(
        val buffer: Int = 0,
        val byteOffset: Int = 0,
        val byteLength: Int = 0,
        val byteStride: Int = 0
    )

    @Serializable
    private data class OdamBuffer(
        val byteLength: Int = 0,
        val uri: String = ""
    )

    @Serializable
    private data class OdamMaterial(
        val name: String = "",
        val emissiveTexture: OdamTexRef? = null,
        val pbrMetallicRoughness: OdamPbr? = null
    )

    @Serializable
    private data class OdamPbr(
        val baseColorTexture: OdamTexRef? = null
    )

    @Serializable
    private data class OdamTexRef(val index: Int = 0)

    @Serializable
    private data class OdamTexture(val source: Int = 0)

    @Serializable
    private data class OdamImage(val uri: String = "")
}
