package com.example.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class StageMeshData(
    val vertexBuffer: FloatBuffer,
    val indexBuffer: IntBuffer,
    val indexCount: Int
)

class ShowroomStageMeshes(
    val floorBase: StageMeshData,
    val centerPad: StageMeshData,
    val neonCyanLines: StageMeshData,
    val neonMagentaLines: StageMeshData,
    val neonBlueLines: StageMeshData,
    val neonYellowLines: StageMeshData,
    val hangarWalls: StageMeshData,
    val hangarWindows: StageMeshData,
    val portalRing: StageMeshData,
    val shadowQuad: StageMeshData,
    val headlightBeams: StageMeshData
)

class GeometryAccumulator(initialCapacity: Int = 1024) {
    private val vertices = ArrayList<Float>(initialCapacity)
    private val indices = ArrayList<Int>(initialCapacity)

    fun addQuad(
        p0: FloatArray,
        p1: FloatArray,
        p2: FloatArray,
        p3: FloatArray,
        doubleSided: Boolean = false
    ) {
        val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
        val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        val n = if (len > 1e-6f) floatArrayOf(nx / len, ny / len, nz / len) else floatArrayOf(0f, 1f, 0f)

        val base = vertices.size / 6
        for (p in listOf(p0, p1, p2, p3)) {
            vertices.add(p[0]); vertices.add(p[1]); vertices.add(p[2])
            vertices.add(n[0]); vertices.add(n[1]); vertices.add(n[2])
        }
        indices.add(base); indices.add(base + 1); indices.add(base + 2)
        indices.add(base); indices.add(base + 2); indices.add(base + 3)

        if (doubleSided) {
            val baseB = vertices.size / 6
            for (p in listOf(p0, p3, p2, p1)) {
                vertices.add(p[0]); vertices.add(p[1]); vertices.add(p[2])
                vertices.add(-n[0]); vertices.add(-n[1]); vertices.add(-n[2])
            }
            indices.add(baseB); indices.add(baseB + 1); indices.add(baseB + 2)
            indices.add(baseB); indices.add(baseB + 2); indices.add(baseB + 3)
        }
    }

    fun addBox(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float) {
        val b0 = floatArrayOf(cx - hx, cy - hy, cz + hz)
        val b1 = floatArrayOf(cx + hx, cy - hy, cz + hz)
        val b2 = floatArrayOf(cx + hx, cy - hy, cz - hz)
        val b3 = floatArrayOf(cx - hx, cy - hy, cz - hz)

        val t0 = floatArrayOf(cx - hx, cy + hy, cz + hz)
        val t1 = floatArrayOf(cx + hx, cy + hy, cz + hz)
        val t2 = floatArrayOf(cx + hx, cy + hy, cz - hz)
        val t3 = floatArrayOf(cx - hx, cy + hy, cz - hz)

        addQuad(t0, t1, t2, t3)
        addQuad(b3, b2, b1, b0)
        addQuad(b0, b1, t1, t0)
        addQuad(b2, b3, t3, t2)
        addQuad(b1, b2, t2, t1)
        addQuad(b3, b0, t0, t3)
    }

    fun addFlatRectY(cx: Float, y: Float, cz: Float, hx: Float, hz: Float) {
        addQuad(
            floatArrayOf(cx - hx, y, cz + hz),
            floatArrayOf(cx + hx, y, cz + hz),
            floatArrayOf(cx + hx, y, cz - hz),
            floatArrayOf(cx - hx, y, cz - hz)
        )
    }

    fun addVerticalRing(cx: Float, cy: Float, cz: Float, rIn: Float, rOut: Float, halfDepth: Float, segments: Int = 36) {
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            // Front & back faces in XY plane
            addQuad(
                floatArrayOf(cx + rIn * c0, cy + rIn * s0, cz + halfDepth),
                floatArrayOf(cx + rOut * c0, cy + rOut * s0, cz + halfDepth),
                floatArrayOf(cx + rOut * c1, cy + rOut * s1, cz + halfDepth),
                floatArrayOf(cx + rIn * c1, cy + rIn * s1, cz + halfDepth),
                doubleSided = true
            )
            // Outer rim thickness
            addQuad(
                floatArrayOf(cx + rOut * c0, cy + rOut * s0, cz + halfDepth),
                floatArrayOf(cx + rOut * c0, cy + rOut * s0, cz - halfDepth),
                floatArrayOf(cx + rOut * c1, cy + rOut * s1, cz - halfDepth),
                floatArrayOf(cx + rOut * c1, cy + rOut * s1, cz + halfDepth),
                doubleSided = true
            )
            // Inner rim thickness
            addQuad(
                floatArrayOf(cx + rIn * c0, cy + rIn * s0, cz - halfDepth),
                floatArrayOf(cx + rIn * c0, cy + rIn * s0, cz + halfDepth),
                floatArrayOf(cx + rIn * c1, cy + rIn * s1, cz + halfDepth),
                floatArrayOf(cx + rIn * c1, cy + rIn * s1, cz - halfDepth),
                doubleSided = true
            )
        }
    }

    fun build(): StageMeshData {
        val vb = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (v in vertices) vb.put(v)
        vb.position(0)

        val ib = ByteBuffer.allocateDirect(indices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer()
        for (i in indices) ib.put(i)
        ib.position(0)

        return StageMeshData(vb, ib, indices.size)
    }
}

object ShowroomStageFactory {

    fun create(): ShowroomStageMeshes {
        // Large sleek blue-slate showroom floor
        val floorBase = GeometryAccumulator().apply {
            addFlatRectY(0f, -0.008f, 0f, 36f, 36f)
        }.build()

        // Darker matte spotlight pad under the parked Gentra (matching screenshot)
        val centerPad = GeometryAccumulator().apply {
            addFlatRectY(0f, -0.002f, 0f, 3.8f, 4.6f)
        }.build()

        val cyan = GeometryAccumulator()
        val magenta = GeometryAccumulator()
        val blue = GeometryAccumulator()
        val yellow = GeometryAccumulator()

        // Neon grid lines across the showroom floor (matching screenshot colors & layout)
        val extent = 32f
        val lineHalf = 0.045f
        val yLine = 0.004f

        // Z-parallel lines (running front-to-back)
        magenta.addFlatRectY(0f, yLine, 0f, 0.06f, extent)
        cyan.addFlatRectY(-5.2f, yLine, 0f, lineHalf, extent)
        cyan.addFlatRectY(5.2f, yLine, 0f, lineHalf, extent)
        yellow.addFlatRectY(-10.4f, yLine, 0f, lineHalf, extent)
        yellow.addFlatRectY(10.4f, yLine, 0f, lineHalf, extent)
        blue.addFlatRectY(-15.6f, yLine, 0f, lineHalf, extent)
        blue.addFlatRectY(15.6f, yLine, 0f, lineHalf, extent)

        // X-parallel lines (running left-to-right)
        blue.addFlatRectY(0f, yLine, 0f, extent, 0.055f)
        cyan.addFlatRectY(0f, yLine, -4.8f, extent, lineHalf)
        cyan.addFlatRectY(0f, yLine, 4.8f, extent, lineHalf)
        yellow.addFlatRectY(0f, yLine, -9.6f, extent, lineHalf)
        yellow.addFlatRectY(0f, yLine, 9.6f, extent, lineHalf)
        magenta.addFlatRectY(0f, yLine, -14.4f, extent, lineHalf)
        magenta.addFlatRectY(0f, yLine, 14.4f, extent, lineHalf)

        // Showroom perimeter dark walls & bright tall rectangular bay windows (top of screenshot)
        val walls = GeometryAccumulator()
        val windows = GeometryAccumulator()
        val rWall = 26f
        val wallSegments = 28
        for (i in 0 until wallSegments) {
            val a0 = (2.0 * PI * i / wallSegments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / wallSegments).toFloat()
            val x0 = rWall * cos(a0); val z0 = rWall * sin(a0)
            val x1 = rWall * cos(a1); val z1 = rWall * sin(a1)
            val wallHeight = 7.5f
            walls.addQuad(
                floatArrayOf(x0, 0f, z0),
                floatArrayOf(x1, 0f, z1),
                floatArrayOf(x1, wallHeight, z1),
                floatArrayOf(x0, wallHeight, z0),
                doubleSided = true
            )
            // Alternating tall illuminated window openings on the gallery wall
            if (i % 2 == 0) {
                val xm0 = x0 + (x1 - x0) * 0.22f
                val zm0 = z0 + (z1 - z0) * 0.22f
                val xm1 = x0 + (x1 - x0) * 0.78f
                val zm1 = z0 + (z1 - z0) * 0.78f
                val inset = 0.985f
                windows.addQuad(
                    floatArrayOf(xm0 * inset, 1.4f, zm0 * inset),
                    floatArrayOf(xm1 * inset, 1.4f, zm1 * inset),
                    floatArrayOf(xm1 * inset, 6.2f, zm1 * inset),
                    floatArrayOf(xm0 * inset, 6.2f, zm0 * inset),
                    doubleSided = true
                )
            }
        }

        // Floating golden portal ring near the car (just like in the screenshot)
        val portal = GeometryAccumulator().apply {
            addVerticalRing(cx = 0f, cy = 0f, cz = 0f, rIn = 0.56f, rOut = 0.68f, halfDepth = 0.05f, segments = 32)
        }.build()

        val shadow = GeometryAccumulator().apply {
            addFlatRectY(0f, 0.006f, 0f, 1.05f, 2.35f)
        }.build()

        val beams = GeometryAccumulator().apply {
            for (side in listOf(1f, -1f)) {
                val sx = side * 0.62f
                addQuad(
                    floatArrayOf(sx - 0.14f, 0.012f, 2.25f),
                    floatArrayOf(sx + 0.14f, 0.012f, 2.25f),
                    floatArrayOf(sx + 0.72f, 0.012f, 4.65f),
                    floatArrayOf(sx - 0.72f, 0.012f, 4.65f)
                )
            }
        }.build()

        return ShowroomStageMeshes(
            floorBase = floorBase,
            centerPad = centerPad,
            neonCyanLines = cyan.build(),
            neonMagentaLines = magenta.build(),
            neonBlueLines = blue.build(),
            neonYellowLines = yellow.build(),
            hangarWalls = walls.build(),
            hangarWindows = windows.build(),
            portalRing = portal,
            shadowQuad = shadow,
            headlightBeams = beams
        )
    }
}
