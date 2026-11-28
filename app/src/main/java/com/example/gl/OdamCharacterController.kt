package com.example.gl

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class OdamCharacterController {

    private class GpuSkinnedPrim(
        val vbo: Int,
        val ebo: Int,
        val indexCount: Int,
        val textureIndex: Int
    )

    private var programId = 0
    private var uMvpMatrix = 0
    private var uModelMatrix = 0
    private var uCameraPos = 0
    private var uBoneTex = 0
    private var uBaseTex = 0
    private var uHasTexture = 0
    private var uFallbackColor = 0
    private var uFogColor = 0
    private var uFogDensity = 0

    private var boneTexId = 0
    private val glTextures = ArrayList<Int>()
    private val gpuPrims = ArrayList<GpuSkinnedPrim>()

    var activeAsset: OdamSceneAsset? = null
        private set

    private var animWorld: Array<FloatArray> = emptyArray()
    private var boneTexBuffer: FloatBuffer? = null
    private val tempMat = FloatArray(16)
    private val modelM = FloatArray(16)
    private val mvpM = FloatArray(16)

    fun initGl() {
        programId = createProgram(SKINNED_VERTEX_SHADER, SKINNED_FRAGMENT_SHADER)
        uMvpMatrix = GLES30.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES30.glGetUniformLocation(programId, "uModelMatrix")
        uCameraPos = GLES30.glGetUniformLocation(programId, "uCameraPos")
        uBoneTex = GLES30.glGetUniformLocation(programId, "uBoneTex")
        uBaseTex = GLES30.glGetUniformLocation(programId, "uBaseTex")
        uHasTexture = GLES30.glGetUniformLocation(programId, "uHasTexture")
        uFallbackColor = GLES30.glGetUniformLocation(programId, "uFallbackColor")
        uFogColor = GLES30.glGetUniformLocation(programId, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(programId, "uFogDensity")
        activeAsset = null
    }

    fun uploadIfNeeded(asset: OdamSceneAsset?) {
        if (asset == null || asset === activeAsset) return
        clearGpu()

        for (p in asset.primitives) {
            val ids = IntArray(2)
            GLES30.glGenBuffers(2, ids, 0)
            p.vertexBuffer.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, p.vertexBuffer.capacity() * 4, p.vertexBuffer, GLES30.GL_STATIC_DRAW)

            p.indexBuffer.position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ids[1])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, p.indexBuffer.capacity() * 4, p.indexBuffer, GLES30.GL_STATIC_DRAW)

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
            gpuPrims.add(GpuSkinnedPrim(ids[0], ids[1], p.indexCount, p.textureIndex))
        }

        for (bmp in asset.bitmaps) {
            glTextures.add(uploadBitmapTexture(bmp))
        }

        val jointCount = asset.jointNodeIndices.size
        boneTexBuffer = ByteBuffer.allocateDirect(jointCount * 16 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        animWorld = Array(asset.nodes.size) { FloatArray(16) }

        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        boneTexId = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F,
            4, jointCount, 0,
            GLES30.GL_RGBA, GLES30.GL_FLOAT, null
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        activeAsset = asset
    }

    fun draw(
        vpMatrix: FloatArray,
        camX: Float, camY: Float, camZ: Float,
        fogR: Float, fogG: Float, fogB: Float, fogDensity: Float,
        worldX: Float, worldY: Float, worldZ: Float, headingDeg: Float,
        walkPhase: Float,
        moveSpeedNorm: Float,
        sitBlend: Float,
        idleTimeSec: Float
    ) {
        val asset = activeAsset ?: return
        val buf = boneTexBuffer ?: return

        updatePoseAndUploadBones(asset, buf, walkPhase, moveSpeedNorm, sitBlend, idleTimeSec)

        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, worldX, worldY, worldZ)
        Matrix.rotateM(modelM, 0, headingDeg, 0f, 1f, 0f)
        Matrix.multiplyMM(mvpM, 0, vpMatrix, 0, modelM, 0)

        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(uMvpMatrix, 1, false, mvpM, 0)
        GLES30.glUniformMatrix4fv(uModelMatrix, 1, false, modelM, 0)
        GLES30.glUniform3f(uCameraPos, camX, camY, camZ)
        GLES30.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uFogDensity, fogDensity)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        GLES30.glUniform1i(uBoneTex, 1)

        for (prim in gpuPrims) {
            val hasTex = prim.textureIndex in glTextures.indices
            GLES30.glUniform1i(uHasTexture, if (hasTex) 1 else 0)
            if (hasTex) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextures[prim.textureIndex])
                GLES30.glUniform1i(uBaseTex, 0)
            } else {
                GLES30.glUniform4f(uFallbackColor, 0.04f, 0.04f, 0.05f, 1.0f)
            }

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, prim.vbo)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, prim.ebo)

            val stride = 64
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 32)
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 48)

            GLES30.glDrawElements(GLES30.GL_TRIANGLES, prim.indexCount, GLES30.GL_UNSIGNED_INT, 0)

            GLES30.glDisableVertexAttribArray(0)
            GLES30.glDisableVertexAttribArray(1)
            GLES30.glDisableVertexAttribArray(2)
            GLES30.glDisableVertexAttribArray(3)
            GLES30.glDisableVertexAttribArray(4)
        }

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun updatePoseAndUploadBones(
        asset: OdamSceneAsset,
        buf: FloatBuffer,
        walkPhase: Float,
        moveSpeedNorm: Float,
        sitBlend: Float,
        idleTimeSec: Float
    ) {
        val bones = asset.bones
        val standWeight = 1f - sitBlend
        val moveWeight = (moveSpeedNorm.coerceIn(0f, 1f)) * standWeight
        val runFactor = ((moveSpeedNorm - 0.38f) / 0.62f).coerceIn(0f, 1f)

        val s = sin(walkPhase)
        val walkLegAmp = (18f + 32f * runFactor) * moveWeight
        val kneeFlexAmp = (14f + 50f * runFactor) * moveWeight
        val armSwingAmp = (16f + 38f * runFactor) * moveWeight
        val breath = sin(idleTimeSec * 2.2f) * 1.4f

        val pelvisDy = sitBlend * (-0.46f) + moveWeight * (abs(cos(walkPhase)) - 0.5f) * (0.025f + 0.055f * runFactor)
        val spinePitch = sitBlend * 5f + moveWeight * (3f + 13f * runFactor) + breath * 0.4f

        val thighLPitch = sitBlend * (-88f) + (-walkLegAmp * s)
        val thighRPitch = sitBlend * (-88f) + (walkLegAmp * s)
        val calfLPitch = sitBlend * 86f + (max(0f, s) * kneeFlexAmp + 8f * runFactor * moveWeight)
        val calfRPitch = sitBlend * 86f + (max(0f, -s) * kneeFlexAmp + 8f * runFactor * moveWeight)
        val footLPitch = sitBlend * 12f
        val footRPitch = sitBlend * 12f

        val armLowerAngleL = -36f + sitBlend * 6f
        val armLowerAngleR = 36f - sitBlend * 6f
        val upperArmLPitch = sitBlend * (-52f) + (armSwingAmp * s) - breath * 0.7f
        val upperArmRPitch = sitBlend * (-52f) + (-armSwingAmp * s) - breath * 0.7f
        val lowerArmLPitch = sitBlend * (-36f) - (10f + 44f * runFactor) * moveWeight
        val lowerArmRPitch = sitBlend * (-36f) - (10f + 44f * runFactor) * moveWeight

        val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

        fun rotateWorldAxis(nodeIdx: Int, angleDeg: Float, wx: Float, wy: Float, wz: Float) {
            if (abs(angleDeg) < 0.01f) return
            val rw = asset.nodes[nodeIdx].restWorldMatrix
            val lx = rw[0] * wx + rw[1] * wy + rw[2] * wz
            val ly = rw[4] * wx + rw[5] * wy + rw[6] * wz
            val lz = rw[8] * wx + rw[9] * wy + rw[10] * wz
            Matrix.rotateM(animWorld[nodeIdx], 0, angleDeg, lx, ly, lz)
        }

        fun walkSkeleton(nodeIdx: Int, parentWorld: FloatArray) {
            if (nodeIdx >= 538) return
            val node = asset.nodes[nodeIdx]
            Matrix.multiplyMM(animWorld[nodeIdx], 0, parentWorld, 0, node.localMatrix, 0)

            when (nodeIdx) {
                bones.pelvis -> {
                    animWorld[nodeIdx][13] += pelvisDy
                }
                bones.spine1 -> rotateWorldAxis(nodeIdx, spinePitch * 0.6f, 1f, 0f, 0f)
                bones.spine2 -> rotateWorldAxis(nodeIdx, spinePitch * 0.4f, 1f, 0f, 0f)
                bones.upperArmL -> {
                    rotateWorldAxis(nodeIdx, armLowerAngleL, 0f, 0f, 1f)
                    rotateWorldAxis(nodeIdx, upperArmLPitch, 1f, 0f, 0f)
                }
                bones.lowerArmL -> rotateWorldAxis(nodeIdx, lowerArmLPitch, 1f, 0f, 0f)
                bones.upperArmR -> {
                    rotateWorldAxis(nodeIdx, armLowerAngleR, 0f, 0f, 1f)
                    rotateWorldAxis(nodeIdx, upperArmRPitch, 1f, 0f, 0f)
                }
                bones.lowerArmR -> rotateWorldAxis(nodeIdx, lowerArmRPitch, 1f, 0f, 0f)
                bones.thighL -> rotateWorldAxis(nodeIdx, thighLPitch, 1f, 0f, 0f)
                bones.calfL -> rotateWorldAxis(nodeIdx, calfLPitch, 1f, 0f, 0f)
                bones.footL -> rotateWorldAxis(nodeIdx, footLPitch, 1f, 0f, 0f)
                bones.thighR -> rotateWorldAxis(nodeIdx, thighRPitch, 1f, 0f, 0f)
                bones.calfR -> rotateWorldAxis(nodeIdx, calfRPitch, 1f, 0f, 0f)
                bones.footR -> rotateWorldAxis(nodeIdx, footRPitch, 1f, 0f, 0f)
            }

            for (child in node.children) {
                walkSkeleton(child, animWorld[nodeIdx])
            }
        }

        walkSkeleton(asset.rootNode, identity)

        buf.position(0)
        val joints = asset.jointNodeIndices
        val ibms = asset.inverseBindMatrices
        for (j in joints.indices) {
            val jNode = joints[j]
            Matrix.multiplyMM(tempMat, 0, animWorld[jNode], 0, ibms, j * 16)
            buf.put(tempMat, 0, 16)
        }
        buf.position(0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0,
            0, 0, 4, joints.size,
            GLES30.GL_RGBA, GLES30.GL_FLOAT, buf
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun uploadBitmapTexture(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    private fun clearGpu() {
        if (gpuPrims.isNotEmpty()) {
            val ids = IntArray(gpuPrims.size * 2)
            for (i in gpuPrims.indices) {
                ids[i * 2] = gpuPrims[i].vbo
                ids[i * 2 + 1] = gpuPrims[i].ebo
            }
            GLES30.glDeleteBuffers(ids.size, ids, 0)
            gpuPrims.clear()
        }
        if (glTextures.isNotEmpty()) {
            val ids = glTextures.toIntArray()
            GLES30.glDeleteTextures(ids.size, ids, 0)
            glTextures.clear()
        }
        if (boneTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(boneTexId), 0)
            boneTexId = 0
        }
    }

    private fun createProgram(vSrc: String, fSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        return s
    }

    companion object {
        private const val SKINNED_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPosition;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aTexCoord;
            layout(location = 3) in vec4 aJoints;
            layout(location = 4) in vec4 aWeights;

            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            uniform sampler2D uBoneTex;

            out vec3 vWorldPos;
            out vec3 vNormal;
            out vec2 vTexCoord;

            mat4 getBone(int j) {
                vec4 c0 = texelFetch(uBoneTex, ivec2(0, j), 0);
                vec4 c1 = texelFetch(uBoneTex, ivec2(1, j), 0);
                vec4 c2 = texelFetch(uBoneTex, ivec2(2, j), 0);
                vec4 c3 = texelFetch(uBoneTex, ivec2(3, j), 0);
                return mat4(c0, c1, c2, c3);
            }

            void main() {
                mat4 skinMat =
                    aWeights.x * getBone(int(aJoints.x + 0.5)) +
                    aWeights.y * getBone(int(aJoints.y + 0.5)) +
                    aWeights.z * getBone(int(aJoints.z + 0.5)) +
                    aWeights.w * getBone(int(aJoints.w + 0.5));

                vec4 localPos = skinMat * vec4(aPosition, 1.0);
                vec3 localNorm = mat3(skinMat) * aNormal;

                vec4 worldPos = uModelMatrix * localPos;
                vWorldPos = worldPos.xyz;
                vNormal = mat3(uModelMatrix) * localNorm;
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * localPos;
            }
        """

        private const val SKINNED_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform vec3 uCameraPos;
            uniform sampler2D uBaseTex;
            uniform int uHasTexture;
            uniform vec4 uFallbackColor;
            uniform vec3 uFogColor;
            uniform float uFogDensity;

            in vec3 vWorldPos;
            in vec3 vNormal;
            in vec2 vTexCoord;
            out vec4 fragColor;

            void main() {
                vec4 texColor = (uHasTexture == 1) ? texture(uBaseTex, vTexCoord) : uFallbackColor;
                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) N = -N;

                vec3 toCam = uCameraPos - vWorldPos;
                float dist = length(toCam);
                vec3 V = toCam / max(dist, 0.0001);

                vec3 keyDir = normalize(vec3(0.55, 0.85, 0.65));
                vec3 rimDir = normalize(vec3(-0.7, 0.45, -0.6));
                float keyDiff = max(dot(N, keyDir), 0.0);
                float rimDiff = max(dot(N, rimDir), 0.0);
                float hemi = 0.5 + 0.5 * N.y;

                vec3 ambient = mix(vec3(0.28, 0.30, 0.35), vec3(0.55, 0.60, 0.68), hemi);
                vec3 light = ambient + vec3(0.85, 0.84, 0.80) * keyDiff + vec3(0.35, 0.52, 0.72) * rimDiff;

                vec3 lit = texColor.rgb * light;
                float fogFactor = clamp(1.0 - exp(-uFogDensity * dist), 0.0, 0.85);
                vec3 finalRgb = mix(lit, uFogColor, fogFactor);
                fragColor = vec4(finalRgb, 1.0);
            }
        """
    }
}
