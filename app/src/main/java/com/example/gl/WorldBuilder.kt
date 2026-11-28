package com.example.gl

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class WorldBoxCollider(
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float
)

data class TrafficCarData(
    var x: Float,
    var z: Float,
    var headingDeg: Float,
    val axisIsZ: Boolean,
    val laneCoord: Float,
    val direction: Float,
    val speedMps: Float,
    val r: Float,
    val g: Float,
    val b: Float
)

class DrivingWorldMeshes(
    val grassTerrain: StageMeshData,
    val asphaltRoads: StageMeshData,
    val roadMarkingsWhite: StageMeshData,
    val roadMarkingsYellow: StageMeshData,
    val sidewalks: StageMeshData,
    val buildingsBody: StageMeshData,
    val buildingsWindows: StageMeshData,
    val treeTrunks: StageMeshData,
    val treeFoliage: StageMeshData,
    val checkpointRing: StageMeshData,
    val trafficCarBody: StageMeshData,
    val trafficCarCabin: StageMeshData,
    val colliders: List<WorldBoxCollider>,
    val checkpointTargets: List<Pair<Float, Float>>,
    val worldHalfExtent: Float
)

object DrivingWorldFactory {

    fun create(): DrivingWorldMeshes {
        val worldHalf = 220f
        val grass = GeometryAccumulator(64).apply {
            addFlatRectY(0f, -0.02f, 0f, worldHalf + 40f, worldHalf + 40f)
        }.build()

        val asphalt = GeometryAccumulator(4096)
        val whiteLines = GeometryAccumulator(8192)
        val yellowLines = GeometryAccumulator(2048)
        val sidewalks = GeometryAccumulator(4096)
        val buildingsBody = GeometryAccumulator(16384)
        val buildingsWindows = GeometryAccumulator(16384)
        val treeTrunks = GeometryAccumulator(4096)
        val treeFoliage = GeometryAccumulator(4096)
        val colliders = ArrayList<WorldBoxCollider>()

        val roadCoords = listOf(-180f, -120f, -60f, 0f, 60f, 120f, 180f)
        val roadHalfW = 7.2f

        // North-South and East-West asphalt avenues
        for (coord in roadCoords) {
            asphalt.addFlatRectY(coord, 0.0f, 0f, roadHalfW, worldHalf - 20f)
            asphalt.addFlatRectY(0f, 0.002f, coord, worldHalf - 20f, roadHalfW)

            // Yellow center stripes along road segments (skip intersections)
            for (seg in -172..168 step 12) {
                val inCross = roadCoords.any { kotlin.math.abs(seg - it) < 9f }
                if (!inCross) {
                    yellowLines.addFlatRectY(coord, 0.012f, seg.toFloat(), 0.14f, 3.2f)
                    yellowLines.addFlatRectY(seg.toFloat(), 0.012f, coord, 3.2f, 0.14f)
                }
            }
            // White edge lines
            for (side in listOf(-1f, 1f)) {
                whiteLines.addFlatRectY(coord + side * (roadHalfW - 0.35f), 0.01f, 0f, 0.12f, worldHalf - 20f)
                whiteLines.addFlatRectY(0f, 0.01f, coord + side * (roadHalfW - 0.35f), worldHalf - 20f, 0.12f)
            }
        }

        // Central open drift/driving plaza around (0, 0)
        asphalt.addFlatRectY(0f, 0.005f, 0f, 24f, 24f)
        // Outer perimeter boundary walls so player stays inside the 3D world
        val borderThick = 2f
        val borderDist = worldHalf - 16f
        buildingsBody.addBox(0f, 1.5f, borderDist, borderDist, 1.5f, borderThick)
        buildingsBody.addBox(0f, 1.5f, -borderDist, borderDist, 1.5f, borderThick)
        buildingsBody.addBox(borderDist, 1.5f, 0f, borderThick, 1.5f, borderDist)
        buildingsBody.addBox(-borderDist, 1.5f, 0f, borderThick, 1.5f, borderDist)

        // Populate city blocks between avenues (-180..+180)
        val blockCenters = listOf(-150f, -90f, -30f, 30f, 90f, 150f)
        for ((bxIdx, bx) in blockCenters.withIndex()) {
            for ((bzIdx, bz) in blockCenters.withIndex()) {
                // Keep central 4 blocks next to (0,0) as an open park & drift square
                val isCenterPlaza = (bx == -30f || bx == 30f) && (bz == -30f || bz == 30f)

                // Concrete sidewalk base for each block
                sidewalks.addBox(bx, 0.07f, bz, 20.5f, 0.07f, 20.5f)

                if (isCenterPlaza) {
                    // Decorative park trees in corners of central plaza blocks
                    for (sx in listOf(-14f, 14f)) {
                        for (sz in listOf(-14f, 14f)) {
                            addTree(treeTrunks, treeFoliage, bx + sx, bz + sz)
                            colliders.add(
                                WorldBoxCollider(
                                    bx + sx - 1.1f, bx + sx + 1.1f,
                                    bz + sz - 1.1f, bz + sz + 1.1f
                                )
                            )
                        }
                    }
                    continue
                }

                // Deterministic variety of city buildings per block
                val hash = ((bxIdx * 7 + bzIdx * 13) and 0xFF)
                val height = 10f + (hash % 5) * 6.5f
                val hx = 10.5f + (hash % 3) * 1.8f
                val hz = 10.5f + ((hash / 3) % 3) * 1.8f

                buildingsBody.addBox(bx, height * 0.5f, bz, hx, height * 0.5f, hz)
                colliders.add(
                    WorldBoxCollider(
                        bx - hx - 0.2f, bx + hx + 0.2f,
                        bz - hz - 0.2f, bz + hz + 0.2f
                    )
                )

                // Lit window bands around building facade
                val floors = (height / 4.2f).toInt().coerceAtLeast(2)
                for (f in 1 until floors) {
                    val wy = f * 3.8f
                    buildingsWindows.addBox(bx, wy, bz + hz + 0.05f, hx * 0.78f, 0.75f, 0.05f)
                    buildingsWindows.addBox(bx, wy, bz - hz - 0.05f, hx * 0.78f, 0.75f, 0.05f)
                    buildingsWindows.addBox(bx + hx + 0.05f, wy, bz, 0.05f, 0.75f, hz * 0.78f)
                    buildingsWindows.addBox(bx - hx - 0.05f, wy, bz, 0.05f, 0.75f, hz * 0.78f)
                }

                // Trees at block corners
                addTree(treeTrunks, treeFoliage, bx - 16.5f, bz + 16.5f)
                addTree(treeTrunks, treeFoliage, bx + 16.5f, bz - 16.5f)
            }
        }

        val checkpointRing = GeometryAccumulator(512).apply {
            addVerticalRing(cx = 0f, cy = 2.0f, cz = 0f, rIn = 2.15f, rOut = 2.65f, halfDepth = 0.22f, segments = 36)
        }.build()

        // Stylized traffic car mesh (facing +Z)
        val trafficBody = GeometryAccumulator(256).apply {
            addBox(0f, 0.52f, 0f, 0.88f, 0.32f, 2.05f)
            addBox(0f, 0.22f, 1.35f, 0.92f, 0.22f, 0.34f)
            addBox(0f, 0.22f, -1.35f, 0.92f, 0.22f, 0.34f)
        }.build()
        val trafficCabin = GeometryAccumulator(128).apply {
            addBox(0f, 1.05f, -0.10f, 0.74f, 0.28f, 1.05f)
        }.build()

        // Checkpoint targets placed cleanly along avenues
        val checkpoints = listOf(
            0f to 42f,
            60f to 60f,
            120f to 0f,
            60f to -60f,
            0f to -120f,
            -60f to -60f,
            -120f to 0f,
            -60f to 60f,
            120f to 120f,
            -120f to -120f
        )

        return DrivingWorldMeshes(
            grassTerrain = grass,
            asphaltRoads = asphalt.build(),
            roadMarkingsWhite = whiteLines.build(),
            roadMarkingsYellow = yellowLines.build(),
            sidewalks = sidewalks.build(),
            buildingsBody = buildingsBody.build(),
            buildingsWindows = buildingsWindows.build(),
            treeTrunks = treeTrunks.build(),
            treeFoliage = treeFoliage.build(),
            checkpointRing = checkpointRing,
            trafficCarBody = trafficBody,
            trafficCarCabin = trafficCabin,
            colliders = colliders,
            checkpointTargets = checkpoints,
            worldHalfExtent = borderDist - 2.5f
        )
    }

    private fun addTree(
        trunks: GeometryAccumulator,
        foliage: GeometryAccumulator,
        x: Float,
        z: Float
    ) {
        trunks.addBox(x, 1.1f, z, 0.28f, 1.1f, 0.28f)
        foliage.addBox(x, 3.0f, z, 1.45f, 1.15f, 1.45f)
        foliage.addBox(x, 4.3f, z, 0.95f, 0.75f, 0.95f)
    }

    fun initialTrafficCars(): List<TrafficCarData> = listOf(
        TrafficCarData(x = -60f, z = -90f, headingDeg = 0f, axisIsZ = true, laneCoord = -60f, direction = 1f, speedMps = 11f, r = 0.22f, g = 0.56f, b = 0.92f),
        TrafficCarData(x = 60f, z = 95f, headingDeg = 180f, axisIsZ = true, laneCoord = 60f, direction = -1f, speedMps = 13f, r = 0.90f, g = 0.24f, b = 0.24f),
        TrafficCarData(x = -85f, z = 60f, headingDeg = 90f, axisIsZ = false, laneCoord = 60f, direction = 1f, speedMps = 10f, r = 0.92f, g = 0.74f, b = 0.18f),
        TrafficCarData(x = 85f, z = -60f, headingDeg = -90f, axisIsZ = false, laneCoord = -60f, direction = -1f, speedMps = 12f, r = 0.85f, g = 0.88f, b = 0.92f)
    )
}
