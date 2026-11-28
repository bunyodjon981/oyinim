package com.example.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.CarId
import com.example.model.CarSeat
import com.example.model.DrivingInputs
import com.example.model.DrivingTelemetry
import com.example.model.GameScreenMode
import com.example.model.GentraCarState
import com.example.model.OnFootInputs
import com.example.model.PlayerCommand
import com.example.model.PlayerPresenceMode
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

class GentraRenderer(
    private val onTelemetryUpdate: (DrivingTelemetry) -> Unit,
    private val onCheckpointCollected: () -> Unit
) : GLSurfaceView.Renderer {

    @Volatile
    var targetState: GentraCarState = GentraCarState()

    @Volatile
    var screenMode: GameScreenMode = GameScreenMode.MAIN_MENU

    @Volatile
    var drivingInputs: DrivingInputs = DrivingInputs()

    @Volatile
    var onFootInputs: OnFootInputs = OnFootInputs()

    @Volatile
    var latestPlayerCommand: PlayerCommand = PlayerCommand()

    @Volatile
    var aiTrafficEnabled: Boolean = true

    @Volatile
    var autoCenterChaseCam: Boolean = true

    @Volatile
    var pendingAsset: GltfSceneAsset? = null

    @Volatile
    var pendingOdamAsset: OdamSceneAsset? = null

    private val odamController = OdamCharacterController()
    private var activeAsset: GltfSceneAsset? = null
    private val gpuMeshes = ArrayList<List<GpuPrimitiveBuffers>>()
    private var stageBuffers: StageGpuBuffers? = null
    private var worldBuffers: WorldGpuBuffers? = null
    private var worldColliders: List<WorldBoxCollider> = emptyList()
    private var checkpointTargets: List<Pair<Float, Float>> = emptyList()
    private var worldHalfExtent: Float = 200f
    private val trafficCars = DrivingWorldFactory.initialTrafficCars()

    private class GpuPrimitiveBuffers(
        val vbo: Int,
        val ebo: Int,
        val indexCount: Int,
        val materialIndex: Int
    )

    private class StageGpuBuffers(
        val floorBase: GpuPrimitiveBuffers,
        val centerPad: GpuPrimitiveBuffers,
        val neonCyan: GpuPrimitiveBuffers,
        val neonMagenta: GpuPrimitiveBuffers,
        val neonBlue: GpuPrimitiveBuffers,
        val neonYellow: GpuPrimitiveBuffers,
        val hangarWalls: GpuPrimitiveBuffers,
        val hangarWindows: GpuPrimitiveBuffers,
        val portalRing: GpuPrimitiveBuffers,
        val shadowQuad: GpuPrimitiveBuffers,
        val headlightBeams: GpuPrimitiveBuffers
    )

    private class WorldGpuBuffers(
        val grass: GpuPrimitiveBuffers,
        val asphalt: GpuPrimitiveBuffers,
        val whiteLines: GpuPrimitiveBuffers,
        val yellowLines: GpuPrimitiveBuffers,
        val sidewalks: GpuPrimitiveBuffers,
        val buildingsBody: GpuPrimitiveBuffers,
        val buildingsWindows: GpuPrimitiveBuffers,
        val treeTrunks: GpuPrimitiveBuffers,
        val treeFoliage: GpuPrimitiveBuffers,
        val checkpointRing: GpuPrimitiveBuffers,
        val trafficCarBody: GpuPrimitiveBuffers,
        val trafficCarCabin: GpuPrimitiveBuffers
    )

    private var programId = 0
    private var uMvpMatrix = 0
    private var uModelMatrix = 0
    private var uCameraPos = 0
    private var uBaseColor = 0
    private var uEmissive = 0
    private var uMetallic = 0
    private var uRoughness = 0
    private var uFogColor = 0
    private var uFogDensity = 0

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val nodeMatrixPool = Array(16) { FloatArray(16) }
    private val scratchMatrix = FloatArray(16)
    private val doorScratchMatrix = FloatArray(16)

    private class TransparentDrawItem(
        val prim: GpuPrimitiveBuffers,
        val matSpec: GltfMaterialSpec,
        val modelMatrix: FloatArray = FloatArray(16)
    )

    private val transparentQueue = ArrayList<TransparentDrawItem>(32)
    private var transparentQueueCount = 0

    // Timing
    private var lastFrameNanos = 0L
    private var animTimeSec = 0f
    private var lastTelemetryNanos = 0L

    // Showroom / shared car animation
    private var doorFL = 0f
    private var doorFR = 0f
    private var doorRL = 0f
    private var doorRR = 0f
    private var hoodAngle = 0f
    private var trunkAngle = 0f
    private var suspensionDrop = 0f
    private var wheelSpin = 0f
    private var steerAngle = 0f

    private var paintR = 0.93f
    private var paintG = 0.95f
    private var paintB = 0.97f
    private var paintMetallic = 0.25f
    private var glassAlpha = 0.56f

    // Showroom camera orbit state
    private var camYaw = -34f
    private var camPitch = 19f
    private var camDist = 4.9f
    private var targetYaw = -34f
    private var targetPitch = 19f
    private var targetDist = 4.9f
    private var lastHandledSnapNonce = -1

    // Driving physics & player presence state
    private var previousMode: GameScreenMode = GameScreenMode.MAIN_MENU
    private var carX = 0f
    private var carZ = 0f
    private var carHeadingDeg = 0f // 0 deg = facing +Z
    private var carSpeedMps = 0f
    private var chaseLookOffsetYaw = 0f
    private var chasePitch = 14f
    private var chaseDist = 6.2f
    private var secondsSinceUserDrag = 5f
    private var checkpointIndex = 0
    private var checkpointsCollected = 0

    // 3D human character state in DRIVING mode
    private var presenceMode: PlayerPresenceMode = PlayerPresenceMode.ON_FOOT
    private var currentSeat: CarSeat = CarSeat.FRONT_LEFT
    private var playerX = 1.95f
    private var playerY = 0f
    private var playerZ = 0.35f
    private var playerHeadingDeg = -90f
    private var playerSpeedMps = 0f
    private var playerMoveNorm = 0f
    private var playerIsRunning = false
    private var walkPhase = 0f
    private var sitBlend = 0f

    private var boardTimer = 0f
    private var boardSeat: CarSeat = CarSeat.FRONT_LEFT
    private var boardStartX = 0f
    private var boardStartZ = 0f
    private var boardStartHeading = 0f
    private var autoDoorSeat: CarSeat? = null
    private var autoDoorOpen = false
    private var lastHandledCommandNonce = 0

    // On-foot orbit camera
    private var onFootCamYaw = 140f
    private var onFootCamPitch = 17f
    private var onFootCamDist = 4.2f
    private var lastCamX = 0f
    private var lastCamY = 2f
    private var lastCamZ = -4f

    fun addCameraDrag(deltaYawDeg: Float, deltaPitchDeg: Float) {
        if (screenMode == GameScreenMode.DRIVING) {
            if (presenceMode == PlayerPresenceMode.IN_CAR) {
                chaseLookOffsetYaw += deltaYawDeg
                chasePitch = (chasePitch + deltaPitchDeg).coerceIn(5f, 65f)
                secondsSinceUserDrag = 0f
            } else {
                onFootCamYaw += deltaYawDeg
                onFootCamPitch = (onFootCamPitch + deltaPitchDeg).coerceIn(5f, 65f)
            }
        } else {
            targetYaw += deltaYawDeg
            targetPitch = (targetPitch + deltaPitchDeg).coerceIn(5f, 75f)
        }
    }

    fun scaleCameraDistance(scaleFactor: Float) {
        if (screenMode == GameScreenMode.DRIVING) {
            if (presenceMode == PlayerPresenceMode.IN_CAR) {
                chaseDist = (chaseDist / scaleFactor).coerceIn(3.6f, 13.0f)
            } else {
                onFootCamDist = (onFootCamDist / scaleFactor).coerceIn(2.4f, 9.5f)
            }
        } else {
            targetDist = (targetDist / scaleFactor).coerceIn(2.6f, 9.0f)
        }
    }

    fun resetDrivingCamera() {
        chaseLookOffsetYaw = 0f
        chasePitch = 14f
        chaseDist = 6.2f
        onFootCamYaw = 140f
        onFootCamPitch = 17f
        onFootCamDist = 4.2f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        programId = createShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        uMvpMatrix = GLES30.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES30.glGetUniformLocation(programId, "uModelMatrix")
        uCameraPos = GLES30.glGetUniformLocation(programId, "uCameraPos")
        uBaseColor = GLES30.glGetUniformLocation(programId, "uBaseColor")
        uEmissive = GLES30.glGetUniformLocation(programId, "uEmissive")
        uMetallic = GLES30.glGetUniformLocation(programId, "uMetallic")
        uRoughness = GLES30.glGetUniformLocation(programId, "uRoughness")
        uFogColor = GLES30.glGetUniformLocation(programId, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(programId, "uFogDensity")

        val stage = ShowroomStageFactory.create()
        stageBuffers = StageGpuBuffers(
            floorBase = uploadStage(stage.floorBase),
            centerPad = uploadStage(stage.centerPad),
            neonCyan = uploadStage(stage.neonCyanLines),
            neonMagenta = uploadStage(stage.neonMagentaLines),
            neonBlue = uploadStage(stage.neonBlueLines),
            neonYellow = uploadStage(stage.neonYellowLines),
            hangarWalls = uploadStage(stage.hangarWalls),
            hangarWindows = uploadStage(stage.hangarWindows),
            portalRing = uploadStage(stage.portalRing),
            shadowQuad = uploadStage(stage.shadowQuad),
            headlightBeams = uploadStage(stage.headlightBeams)
        )

        val world = DrivingWorldFactory.create()
        worldColliders = world.colliders
        checkpointTargets = world.checkpointTargets
        worldHalfExtent = world.worldHalfExtent
        worldBuffers = WorldGpuBuffers(
            grass = uploadStage(world.grassTerrain),
            asphalt = uploadStage(world.asphaltRoads),
            whiteLines = uploadStage(world.roadMarkingsWhite),
            yellowLines = uploadStage(world.roadMarkingsYellow),
            sidewalks = uploadStage(world.sidewalks),
            buildingsBody = uploadStage(world.buildingsBody),
            buildingsWindows = uploadStage(world.buildingsWindows),
            treeTrunks = uploadStage(world.treeTrunks),
            treeFoliage = uploadStage(world.treeFoliage),
            checkpointRing = uploadStage(world.checkpointRing),
            trafficCarBody = uploadStage(world.trafficCarBody),
            trafficCarCabin = uploadStage(world.trafficCarCabin)
        )

        activeAsset = null
        odamController.initGl()
        lastFrameNanos = System.nanoTime()
        lastTelemetryNanos = lastFrameNanos
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.15f, 340f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now
        animTimeSec += dt
        secondsSinceUserDrag += dt

        val asset = pendingAsset
        if (asset != null && asset !== activeAsset) {
            uploadGltfAsset(asset)
        }
        odamController.uploadIfNeeded(pendingOdamAsset)

        val mode = screenMode
        val state = targetState
        val inputs = drivingInputs
        val footInputs = onFootInputs

        if (mode == GameScreenMode.DRIVING && previousMode != GameScreenMode.DRIVING) {
            carX = 0f
            carZ = 0f
            carHeadingDeg = 0f
            carSpeedMps = 0f
            chaseLookOffsetYaw = 0f
            chasePitch = 14f
            chaseDist = 6.2f
            presenceMode = PlayerPresenceMode.ON_FOOT
            currentSeat = CarSeat.FRONT_LEFT
            playerX = 1.95f
            playerY = 0f
            playerZ = 0.35f
            playerHeadingDeg = -90f
            playerSpeedMps = 0f
            playerMoveNorm = 0f
            playerIsRunning = false
            sitBlend = 0f
            autoDoorSeat = null
            autoDoorOpen = false
            onFootCamYaw = 135f
            onFootCamPitch = 17f
            onFootCamDist = 4.2f
            lastHandledCommandNonce = latestPlayerCommand.nonce
        } else if (mode != GameScreenMode.DRIVING && previousMode == GameScreenMode.DRIVING) {
            targetYaw = -34f
            targetPitch = 19f
            targetDist = 4.9f
            camYaw = -34f
            camPitch = 19f
            camDist = 4.9f
            autoDoorSeat = null
            autoDoorOpen = false
        }
        previousMode = mode

        if (mode == GameScreenMode.DRIVING) {
            handlePlayerCommands()
            updatePresenceAndWorld(inputs, footInputs, dt)
            if (aiTrafficEnabled) {
                updateTrafficCars(dt)
            }
            if (now - lastTelemetryNanos > 75_000_000L) {
                lastTelemetryNanos = now
                val target = checkpointTargets.getOrNull(checkpointIndex) ?: (0f to 42f)
                val refX = if (presenceMode == PlayerPresenceMode.IN_CAR) carX else playerX
                val refZ = if (presenceMode == PlayerPresenceMode.IN_CAR) carZ else playerZ
                val cpDistMeters = hypot((target.first - refX).toDouble(), (target.second - refZ).toDouble()).roundToInt()
                val speedKmh = abs(carSpeedMps * 3.6f).roundToInt()
                val canDrive = presenceMode == PlayerPresenceMode.IN_CAR && currentSeat == CarSeat.FRONT_LEFT
                val gear = when {
                    !canDrive -> "P"
                    carSpeedMps < -0.4f -> "R"
                    speedKmh <= 1 && !inputs.throttle -> "P"
                    else -> "D"
                }
                val distToCar = hypot((carX - playerX).toDouble(), (carZ - playerZ).toDouble()).toFloat()
                onTelemetryUpdate(
                    DrivingTelemetry(
                        speedKmh = speedKmh,
                        gear = gear,
                        checkpointDistanceMeters = cpDistMeters,
                        checkpointsCollected = checkpointsCollected,
                        carX = carX,
                        carZ = carZ,
                        presenceMode = presenceMode,
                        currentSeat = currentSeat,
                        distanceToCarMeters = distToCar,
                        nearCar = distToCar <= 5.2f,
                        playerSpeedKmh = (playerSpeedMps * 3.6f).roundToInt(),
                        isRunning = playerIsRunning
                    )
                )
            }
        }

        updateSharedAnimations(state, mode, dt)

        if (mode == GameScreenMode.DRIVING) {
            GLES30.glClearColor(0.08f, 0.14f, 0.23f, 1.0f)
        } else {
            GLES30.glClearColor(0.18f, 0.24f, 0.34f, 1.0f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(programId)

        if (mode == GameScreenMode.DRIVING) {
            GLES30.glUniform3f(uFogColor, 0.08f, 0.14f, 0.23f)
            GLES30.glUniform1f(uFogDensity, 0.0042f)
            if (presenceMode == PlayerPresenceMode.IN_CAR) {
                setupDrivingCamera()
            } else {
                setupOnFootCamera()
            }
            drawDrivingWorld()
        } else {
            GLES30.glUniform3f(uFogColor, 0.18f, 0.24f, 0.34f)
            GLES30.glUniform1f(uFogDensity, 0.012f)
            setupShowroomCamera(mode)
            drawShowroomEnvironment()
        }

        // Draw car opaque geometry (queues transparent glass)
        val brakingInCar = mode == GameScreenMode.DRIVING &&
            presenceMode == PlayerPresenceMode.IN_CAR &&
            currentSeat == CarSeat.FRONT_LEFT &&
            (inputs.brake || inputs.handbrake)
        val effectiveCarState = if (brakingInCar) {
            state.copy(brakeLightsOn = true)
        } else {
            state
        }
        drawCarOpaquePass(
            posX = if (mode == GameScreenMode.DRIVING) carX else 0f,
            posZ = if (mode == GameScreenMode.DRIVING) carZ else 0f,
            headingDeg = if (mode == GameScreenMode.DRIVING) carHeadingDeg else 0f,
            state = effectiveCarState
        )

        // Draw the 3D human character BEFORE transparent car windows so glass alpha-blends cleanly over seated rider
        if (mode == GameScreenMode.DRIVING) {
            odamController.draw(
                vpMatrix = vpMatrix,
                camX = lastCamX,
                camY = lastCamY,
                camZ = lastCamZ,
                fogR = 0.08f,
                fogG = 0.14f,
                fogB = 0.23f,
                fogDensity = 0.0042f,
                worldX = playerX,
                worldY = playerY,
                worldZ = playerZ,
                headingDeg = playerHeadingDeg,
                walkPhase = walkPhase,
                moveSpeedNorm = playerMoveNorm,
                sitBlend = sitBlend,
                idleTimeSec = animTimeSec
            )
            GLES30.glUseProgram(programId)
        }

        // Flush transparent car glass pass
        flushCarTransparentPass(effectiveCarState)
    }

    private fun setupShowroomCamera(mode: GameScreenMode) {
        val yawRad = camYaw * (PI.toFloat() / 180f)
        val pitchRad = camPitch * (PI.toFloat() / 180f)
        val lookY = if (mode == GameScreenMode.MAIN_MENU) 0.42f else 0.52f
        val eyeX = camDist * cos(pitchRad) * sin(yawRad)
        val eyeY = lookY + camDist * sin(pitchRad)
        val eyeZ = camDist * cos(pitchRad) * cos(yawRad)

        lastCamX = eyeX; lastCamY = eyeY; lastCamZ = eyeZ
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, 0f, lookY, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        GLES30.glUniform3f(uCameraPos, eyeX, eyeY, eyeZ)
    }

    private fun setupDrivingCamera() {
        val totalYaw = carHeadingDeg + 180f + chaseLookOffsetYaw
        val yawRad = totalYaw * (PI.toFloat() / 180f)
        val pitchRad = chasePitch * (PI.toFloat() / 180f)

        val eyeX = carX + chaseDist * cos(pitchRad) * sin(yawRad)
        val eyeY = 0.85f + chaseDist * sin(pitchRad)
        val eyeZ = carZ + chaseDist * cos(pitchRad) * cos(yawRad)

        val aheadRad = carHeadingDeg * (PI.toFloat() / 180f)
        val lookX = carX + 1.2f * sin(aheadRad)
        val lookZ = carZ + 1.2f * cos(aheadRad)

        lastCamX = eyeX; lastCamY = eyeY; lastCamZ = eyeZ
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, 0.85f, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        GLES30.glUniform3f(uCameraPos, eyeX, eyeY, eyeZ)
    }

    private fun setupOnFootCamera() {
        val yawRad = onFootCamYaw * (PI.toFloat() / 180f)
        val pitchRad = onFootCamPitch * (PI.toFloat() / 180f)
        val targetY = 1.15f
        val eyeX = playerX + onFootCamDist * cos(pitchRad) * sin(yawRad)
        val eyeY = targetY + onFootCamDist * sin(pitchRad)
        val eyeZ = playerZ + onFootCamDist * cos(pitchRad) * cos(yawRad)

        lastCamX = eyeX; lastCamY = eyeY; lastCamZ = eyeZ
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, playerX, targetY, playerZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        GLES30.glUniform3f(uCameraPos, eyeX, eyeY, eyeZ)
    }

    private fun drawShowroomEnvironment() {
        val stage = stageBuffers ?: return
        val id = nodeMatrixPool[0].also { Matrix.setIdentityM(it, 0) }

        drawBuffer(stage.floorBase, id, 0.30f, 0.39f, 0.50f, 1f, 0f, 0.10f, 0.72f)
        drawBuffer(stage.centerPad, id, 0.16f, 0.21f, 0.29f, 1f, 0f, 0.08f, 0.80f)
        drawBuffer(stage.hangarWalls, id, 0.12f, 0.15f, 0.20f, 1f, 0f, 0.05f, 0.85f)
        drawBuffer(stage.hangarWindows, id, 0.55f, 0.62f, 0.72f, 1f, 0.55f, 0.10f, 0.40f)

        // Glowing neon grid strips matching screenshot
        drawBuffer(stage.neonCyan, id, 0.15f, 0.95f, 1.0f, 1f, 1.45f, 0f, 0.5f)
        drawBuffer(stage.neonMagenta, id, 1.0f, 0.22f, 0.78f, 1f, 1.55f, 0f, 0.5f)
        drawBuffer(stage.neonBlue, id, 0.38f, 0.42f, 1.0f, 1f, 1.45f, 0f, 0.5f)
        drawBuffer(stage.neonYellow, id, 1.0f, 0.90f, 0.22f, 1f, 1.45f, 0f, 0.5f)

        // Floating glowing gold ring near the parked Gentra (like the screenshot)
        val portalM = nodeMatrixPool[1]
        Matrix.setIdentityM(portalM, 0)
        val bobY = 0.88f + 0.08f * sin(animTimeSec * 2.1f)
        Matrix.translateM(portalM, 0, -2.9f, bobY, -1.6f)
        Matrix.rotateM(portalM, 0, animTimeSec * 28f, 0f, 1f, 0f)
        drawBuffer(stage.portalRing, portalM, 1.0f, 0.88f, 0.24f, 1f, 1.5f, 0.2f, 0.2f)
    }

    private fun drawDrivingWorld() {
        val world = worldBuffers ?: return
        val id = nodeMatrixPool[0].also { Matrix.setIdentityM(it, 0) }

        drawBuffer(world.grass, id, 0.16f, 0.28f, 0.21f, 1f, 0f, 0.0f, 0.92f)
        drawBuffer(world.asphalt, id, 0.15f, 0.17f, 0.20f, 1f, 0f, 0.02f, 0.82f)
        drawBuffer(world.sidewalks, id, 0.34f, 0.38f, 0.44f, 1f, 0f, 0.04f, 0.78f)
        drawBuffer(world.whiteLines, id, 0.85f, 0.88f, 0.92f, 1f, 0.18f, 0f, 0.6f)
        drawBuffer(world.yellowLines, id, 0.95f, 0.76f, 0.15f, 1f, 0.24f, 0f, 0.6f)
        drawBuffer(world.buildingsBody, id, 0.20f, 0.25f, 0.34f, 1f, 0f, 0.12f, 0.68f)
        drawBuffer(world.buildingsWindows, id, 0.52f, 0.82f, 0.98f, 1f, 0.65f, 0.2f, 0.25f)
        drawBuffer(world.treeTrunks, id, 0.36f, 0.24f, 0.16f, 1f, 0f, 0f, 0.9f)
        drawBuffer(world.treeFoliage, id, 0.14f, 0.46f, 0.26f, 1f, 0f, 0f, 0.85f)

        // Active glowing checkpoint ring
        val cp = checkpointTargets.getOrNull(checkpointIndex) ?: (0f to 42f)
        val cpM = nodeMatrixPool[1]
        Matrix.setIdentityM(cpM, 0)
        Matrix.translateM(cpM, 0, cp.first, 0.2f * sin(animTimeSec * 2.5f), cp.second)
        Matrix.rotateM(cpM, 0, animTimeSec * 45f, 0f, 1f, 0f)
        drawBuffer(world.checkpointRing, cpM, 1.0f, 0.86f, 0.18f, 1f, 1.45f, 0.2f, 0.2f)

        // AI cruise traffic cars
        if (aiTrafficEnabled) {
            val carM = nodeMatrixPool[1]
            for (tc in trafficCars) {
                Matrix.setIdentityM(carM, 0)
                Matrix.translateM(carM, 0, tc.x, 0f, tc.z)
                Matrix.rotateM(carM, 0, tc.headingDeg, 0f, 1f, 0f)
                drawBuffer(world.trafficCarBody, carM, tc.r, tc.g, tc.b, 1f, 0f, 0.45f, 0.28f)
                drawBuffer(world.trafficCarCabin, carM, 0.10f, 0.14f, 0.20f, 1f, 0.05f, 0.3f, 0.15f)
            }
        }
    }

    private fun drawCarOpaquePass(
        posX: Float,
        posZ: Float,
        headingDeg: Float,
        state: GentraCarState
    ) {
        val stage = stageBuffers ?: return
        val loadedAsset = activeAsset ?: return

        val carWorldM = nodeMatrixPool[0]
        Matrix.setIdentityM(carWorldM, 0)
        Matrix.translateM(carWorldM, 0, posX, 0f, posZ)
        Matrix.rotateM(carWorldM, 0, headingDeg, 0f, 1f, 0f)

        // Shadow & headlight cones on ground under car
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        drawBuffer(stage.shadowQuad, carWorldM, 0.01f, 0.01f, 0.02f, 0.65f, 0f, 0f, 1f)
        if (state.headlightsOn) {
            drawBuffer(stage.headlightBeams, carWorldM, 0.86f, 0.94f, 1.0f, 0.18f, 0.8f, 0f, 1f)
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // Root transform aligning model tires to Y=0 and front to +Z
        val cfg = loadedAsset.carConfig
        Matrix.translateM(carWorldM, 0, 0f, cfg.rootOffsetY, cfg.rootOffsetZ)
        Matrix.rotateM(carWorldM, 0, cfg.rootYawDeg, 0f, 1f, 0f)
        if (cfg.rootScale != 1f) {
            Matrix.scaleM(carWorldM, 0, cfg.rootScale, cfg.rootScale, cfg.rootScale)
        }

        transparentQueueCount = 0
        val hazardBlinkOn = state.hazardsOn && ((animTimeSec * 1.8f).toInt() % 2 == 0)

        for (rootIdx in loadedAsset.rootNodes) {
            renderNodeRecursive(
                asset = loadedAsset,
                nodeIdx = rootIdx,
                parentNodeIdx = -1,
                depth = 1,
                state = state,
                hazardBlinkOn = hazardBlinkOn
            )
        }
    }

    private fun flushCarTransparentPass(state: GentraCarState) {
        if (transparentQueueCount == 0) return
        val hazardBlinkOn = state.hazardsOn && ((animTimeSec * 1.8f).toInt() % 2 == 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (i in 0 until transparentQueueCount) {
            val item = transparentQueue[i]
            drawMaterialMesh(item.prim, item.modelMatrix, item.matSpec, state, hazardBlinkOn)
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun isMalibuWheelNode(nodeIdx: Int): Boolean = when (nodeIdx) {
        4, 6, 8, 10, 12, 14,
        61, 63, 65, 67,
        254, 256, 258, 260,
        283, 285 -> true
        else -> false
    }

    private fun renderNodeRecursive(
        asset: GltfSceneAsset,
        nodeIdx: Int,
        parentNodeIdx: Int,
        depth: Int,
        state: GentraCarState,
        hazardBlinkOn: Boolean
    ) {
        val node = asset.nodes[nodeIdx]
        val parentM = nodeMatrixPool[depth - 1]
        val currentM = nodeMatrixPool[depth]

        val isMalibu = asset.carConfig.id == CarId.MALIBU
        if (isMalibu && parentNodeIdx == 3 && !isMalibuWheelNode(nodeIdx) && suspensionDrop != 0f) {
            System.arraycopy(parentM, 0, scratchMatrix, 0, 16)
            Matrix.translateM(scratchMatrix, 0, 0f, suspensionDrop / asset.carConfig.rootScale, 0f)
            Matrix.multiplyMM(currentM, 0, scratchMatrix, 0, node.localMatrix, 0)
        } else {
            Matrix.multiplyMM(currentM, 0, parentM, 0, node.localMatrix, 0)
        }

        if (!isMalibu) {
            when (node.name) {
                "chassis_dummy" -> {
                    if (suspensionDrop != 0f) {
                        Matrix.translateM(currentM, 0, 0f, 0f, suspensionDrop)
                    }
                }
                "door_lf_ok" -> if (doorFL != 0f) Matrix.rotateM(currentM, 0, -doorFL, 0f, 0f, 1f)
                "door_rf_ok" -> if (doorFR != 0f) Matrix.rotateM(currentM, 0, doorFR, 0f, 0f, 1f)
                "door_lr_ok" -> if (doorRL != 0f) Matrix.rotateM(currentM, 0, -doorRL, 0f, 0f, 1f)
                "door_rr_ok" -> if (doorRR != 0f) Matrix.rotateM(currentM, 0, doorRR, 0f, 0f, 1f)
                "kapot" -> if (hoodAngle != 0f) Matrix.rotateM(currentM, 0, hoodAngle, 1f, 0f, 0f)
                "boot" -> if (trunkAngle != 0f) Matrix.rotateM(currentM, 0, -trunkAngle, 1f, 0f, 0f)
                "wheel_rf_dummy" -> {
                    if (steerAngle != 0f) Matrix.rotateM(currentM, 0, steerAngle, 0f, 0f, 1f)
                    if (wheelSpin != 0f) Matrix.rotateM(currentM, 0, -wheelSpin, 1f, 0f, 0f)
                }
                "wheel_rf_dummy.003" -> {
                    if (steerAngle != 0f) Matrix.rotateM(currentM, 0, steerAngle, 0f, 0f, 1f)
                    if (wheelSpin != 0f) Matrix.rotateM(currentM, 0, wheelSpin, 1f, 0f, 0f)
                }
                "wheel_rf_dummy.001" -> {
                    if (wheelSpin != 0f) Matrix.rotateM(currentM, 0, -wheelSpin, 1f, 0f, 0f)
                }
                "wheel_rf_dummy.002" -> {
                    if (wheelSpin != 0f) Matrix.rotateM(currentM, 0, wheelSpin, 1f, 0f, 0f)
                }
            }
        } else if (isMalibuWheelNode(nodeIdx)) {
            val isFront = when (nodeIdx) {
                4, 6, 67, 260, 283, 285, 61, 254 -> true
                else -> false
            }
            val isLeftSide = when (nodeIdx) {
                4, 6, 67, 260, 8, 10, 65, 258 -> true
                else -> false
            }
            if (steerAngle != 0f && isFront || wheelSpin != 0f) {
                Matrix.translateM(currentM, 0, -785.5f, 440.1f, 1778.6f)
                if (isFront && steerAngle != 0f) {
                    Matrix.rotateM(currentM, 0, steerAngle, 0f, 1f, 0f)
                }
                if (wheelSpin != 0f) {
                    val spinDir = if (isLeftSide) -wheelSpin else wheelSpin
                    Matrix.rotateM(currentM, 0, spinDir, 1f, 0f, 0f)
                }
                Matrix.translateM(currentM, 0, 785.5f, -440.1f, -1778.6f)
            }
        }

        val meshIdx = node.meshIndex
        if (meshIdx != null && meshIdx < gpuMeshes.size) {
            val meshData = asset.meshes[meshIdx]
            val drawMatrix = if (isMalibu && meshData.doorPart != DoorPart.NONE) {
                System.arraycopy(currentM, 0, doorScratchMatrix, 0, 16)
                when (meshData.doorPart) {
                    DoorPart.FRONT_LEFT -> if (doorFL != 0f) {
                        Matrix.translateM(doorScratchMatrix, 0, 875f, 0f, 1287f)
                        Matrix.rotateM(doorScratchMatrix, 0, -doorFL, 0f, 1f, 0f)
                        Matrix.translateM(doorScratchMatrix, 0, -875f, 0f, -1287f)
                    }
                    DoorPart.FRONT_RIGHT -> if (doorFR != 0f) {
                        Matrix.translateM(doorScratchMatrix, 0, -875f, 0f, 1298f)
                        Matrix.rotateM(doorScratchMatrix, 0, doorFR, 0f, 1f, 0f)
                        Matrix.translateM(doorScratchMatrix, 0, 875f, 0f, -1298f)
                    }
                    DoorPart.REAR_LEFT -> if (doorRL != 0f) {
                        Matrix.translateM(doorScratchMatrix, 0, 875f, 0f, 102f)
                        Matrix.rotateM(doorScratchMatrix, 0, -doorRL, 0f, 1f, 0f)
                        Matrix.translateM(doorScratchMatrix, 0, -875f, 0f, -102f)
                    }
                    DoorPart.REAR_RIGHT -> if (doorRR != 0f) {
                        Matrix.translateM(doorScratchMatrix, 0, -875f, 0f, 114f)
                        Matrix.rotateM(doorScratchMatrix, 0, doorRR, 0f, 1f, 0f)
                        Matrix.translateM(doorScratchMatrix, 0, 875f, 0f, -114f)
                    }
                    DoorPart.NONE -> Unit
                }
                doorScratchMatrix
            } else {
                currentM
            }

            val prims = gpuMeshes[meshIdx]
            for (prim in prims) {
                val matSpec = asset.materials.getOrElse(prim.materialIndex) {
                    asset.materials.first()
                }
                if (matSpec.isTransparent) {
                    enqueueTransparent(prim, matSpec, drawMatrix)
                } else {
                    drawMaterialMesh(prim, drawMatrix, matSpec, state, hazardBlinkOn)
                }
            }
        }

        if (depth + 1 < nodeMatrixPool.size) {
            for (childIdx in node.children) {
                renderNodeRecursive(asset, childIdx, nodeIdx, depth + 1, state, hazardBlinkOn)
            }
        }
    }

    private fun handlePlayerCommands() {
        val cmd = latestPlayerCommand
        if (cmd.nonce == lastHandledCommandNonce) return
        lastHandledCommandNonce = cmd.nonce

        cmd.enterSeat?.let { seat ->
            if (presenceMode == PlayerPresenceMode.ON_FOOT) {
                val dist = hypot((carX - playerX).toDouble(), (carZ - playerZ).toDouble()).toFloat()
                if (dist <= 5.5f) {
                    presenceMode = PlayerPresenceMode.ENTERING_CAR
                    currentSeat = seat
                    boardSeat = seat
                    boardTimer = 0f
                    boardStartX = playerX
                    boardStartZ = playerZ
                    boardStartHeading = playerHeadingDeg
                    autoDoorSeat = seat
                    autoDoorOpen = true
                    carSpeedMps = 0f
                }
            }
        }

        if (cmd.exitCar && presenceMode == PlayerPresenceMode.IN_CAR) {
            carSpeedMps = 0f
            presenceMode = PlayerPresenceMode.EXITING_CAR
            boardSeat = currentSeat
            boardTimer = 0f
            autoDoorSeat = currentSeat
            autoDoorOpen = true
        }

        cmd.switchSeat?.let { newSeat ->
            if (presenceMode == PlayerPresenceMode.IN_CAR) {
                currentSeat = newSeat
            }
        }
    }

    private fun updatePresenceAndWorld(inputs: DrivingInputs, footInputs: OnFootInputs, dt: Float) {
        when (presenceMode) {
            PlayerPresenceMode.ON_FOOT -> {
                updateParkedCarCoasting(dt)
                updateOnFootMovement(footInputs, dt)
            }
            PlayerPresenceMode.ENTERING_CAR -> {
                updateParkedCarCoasting(dt)
                updateEnteringCar(dt)
            }
            PlayerPresenceMode.IN_CAR -> {
                val activeInputs = if (currentSeat == CarSeat.FRONT_LEFT) inputs else DrivingInputs()
                updateDrivingPhysics(activeInputs, dt)
                val (sx, sy, sz) = seatWorldPos(currentSeat)
                playerX = sx
                playerY = sy
                playerZ = sz
                playerHeadingDeg = carHeadingDeg
                playerSpeedMps = 0f
                playerMoveNorm = 0f
                playerIsRunning = false
                sitBlend = 1f
            }
            PlayerPresenceMode.EXITING_CAR -> {
                updateParkedCarCoasting(dt)
                updateExitingCar(dt)
            }
        }
    }

    private fun updateParkedCarCoasting(dt: Float) {
        if (abs(carSpeedMps) > 0.02f) {
            val drop = 16f * dt
            carSpeedMps = when {
                carSpeedMps > drop -> carSpeedMps - drop
                carSpeedMps < -drop -> carSpeedMps + drop
                else -> 0f
            }
            val rad = carHeadingDeg * (PI.toFloat() / 180f)
            carX = (carX + sin(rad) * carSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)
            carZ = (carZ + cos(rad) * carSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)
            val wheelRadius = activeAsset?.carConfig?.wheelRadiusM ?: 0.316f
            wheelSpin = (wheelSpin + (carSpeedMps / wheelRadius) * (180f / PI.toFloat()) * dt) % 360f
        } else {
            carSpeedMps = 0f
        }
    }

    private fun updateOnFootMovement(footInputs: OnFootInputs, dt: Float) {
        val rawMag = hypot(footInputs.moveX.toDouble(), footInputs.moveY.toDouble()).toFloat().coerceIn(0f, 1f)
        sitBlend = lerp(sitBlend, 0f, (dt * 8f).coerceIn(0f, 1f))
        playerY = 0f

        if (rawMag > 0.06f) {
            val camYawRad = onFootCamYaw * (PI.toFloat() / 180f)
            val fwdX = -sin(camYawRad)
            val fwdZ = -cos(camYawRad)
            val rightX = cos(camYawRad)
            val rightZ = -sin(camYawRad)

            var dirX = fwdX * footInputs.moveY + rightX * footInputs.moveX
            var dirZ = fwdZ * footInputs.moveY + rightZ * footInputs.moveX
            val dirLen = hypot(dirX.toDouble(), dirZ.toDouble()).toFloat().coerceAtLeast(0.0001f)
            dirX /= dirLen
            dirZ /= dirLen

            val running = footInputs.sprint || rawMag > 0.72f
            playerIsRunning = running
            val targetSpeed = if (running) {
                if (footInputs.sprint) 7.1f else 6.4f
            } else {
                // Slow gentle walk when moving slowly
                val walkRatio = (rawMag / 0.72f).coerceIn(0.15f, 1f)
                1.4f + 1.3f * walkRatio
            }
            val targetNorm = if (running) 1.0f else (0.20f + 0.16f * (rawMag / 0.72f).coerceIn(0f, 1f))

            playerSpeedMps = lerp(playerSpeedMps, targetSpeed, (dt * 10f).coerceIn(0f, 1f))
            playerMoveNorm = lerp(playerMoveNorm, targetNorm, (dt * 10f).coerceIn(0f, 1f))

            val targetHeading = atan2(dirX.toDouble(), dirZ.toDouble()).toFloat() * (180f / PI.toFloat())
            playerHeadingDeg = lerpAngleDeg(playerHeadingDeg, targetHeading, (dt * 12f).coerceIn(0f, 1f))

            var nextX = (playerX + dirX * playerSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)
            var nextZ = (playerZ + dirZ * playerSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)

            // Collide against buildings & trees
            val pRadius = 0.38f
            var blockedX = false
            var blockedZ = false
            for (box in worldColliders) {
                if (nextX + pRadius > box.minX && nextX - pRadius < box.maxX &&
                    playerZ + pRadius > box.minZ && playerZ - pRadius < box.maxZ
                ) {
                    blockedX = true
                }
                if (playerX + pRadius > box.minX && playerX - pRadius < box.maxX &&
                    nextZ + pRadius > box.minZ && nextZ - pRadius < box.maxZ
                ) {
                    blockedZ = true
                }
            }
            if (!blockedX) playerX = nextX
            if (!blockedZ) playerZ = nextZ

            // Push softly out of parked car body circles
            val carRad = carHeadingDeg * (PI.toFloat() / 180f)
            val carFwdX = sin(carRad)
            val carFwdZ = cos(carRad)
            val minSep = 1.44f
            for (offsetZ in floatArrayOf(-1.05f, 1.05f)) {
                val cx = carX + carFwdX * offsetZ
                val cz = carZ + carFwdZ * offsetZ
                val dx = playerX - cx
                val dz = playerZ - cz
                val d = hypot(dx.toDouble(), dz.toDouble()).toFloat()
                if (d in 0.001f..minSep) {
                    playerX = cx + (dx / d) * minSep
                    playerZ = cz + (dz / d) * minSep
                }
            }

            val strideRate = if (running) 10.5f else 5.2f
            walkPhase = (walkPhase + dt * strideRate * (playerSpeedMps / if (running) 6.4f else 2.2f)) % (2f * PI.toFloat())
        } else {
            playerIsRunning = false
            playerSpeedMps = lerp(playerSpeedMps, 0f, (dt * 12f).coerceIn(0f, 1f))
            playerMoveNorm = lerp(playerMoveNorm, 0f, (dt * 12f).coerceIn(0f, 1f))
        }

        // Collect checkpoint on foot as well
        if (checkpointTargets.isNotEmpty()) {
            val cp = checkpointTargets[checkpointIndex]
            val dist = hypot((cp.first - playerX).toDouble(), (cp.second - playerZ).toDouble())
            if (dist < 2.5) {
                checkpointIndex = (checkpointIndex + 1) % checkpointTargets.size
                checkpointsCollected++
                onCheckpointCollected()
            }
        }
    }

    private fun updateEnteringCar(dt: Float) {
        boardTimer += dt
        val duration = 1.15f
        val (outX, outZ) = doorOutsideWorldPos(boardSeat)
        val (seatX, seatY, seatZ) = seatWorldPos(boardSeat)
        val inwardHeading = atan2((seatX - outX).toDouble(), (seatZ - outZ).toDouble()).toFloat() * (180f / PI.toFloat())

        when {
            boardTimer < 0.36f -> {
                val t = smoothStep(boardTimer / 0.36f)
                autoDoorSeat = boardSeat
                autoDoorOpen = true
                playerX = lerp(boardStartX, outX, t)
                playerZ = lerp(boardStartZ, outZ, t)
                playerY = 0f
                playerHeadingDeg = lerpAngleDeg(boardStartHeading, inwardHeading, t)
                playerMoveNorm = 0.28f
                playerIsRunning = false
                walkPhase = (walkPhase + dt * 6.5f) % (2f * PI.toFloat())
                sitBlend = 0f
            }
            boardTimer < 0.86f -> {
                val t = smoothStep((boardTimer - 0.36f) / 0.50f)
                autoDoorSeat = boardSeat
                autoDoorOpen = true
                playerX = lerp(outX, seatX, t)
                playerZ = lerp(outZ, seatZ, t)
                playerY = lerp(0f, seatY, t)
                playerHeadingDeg = lerpAngleDeg(inwardHeading, carHeadingDeg, t)
                playerMoveNorm = lerp(0.22f, 0f, t)
                sitBlend = t
            }
            boardTimer < duration -> {
                autoDoorSeat = boardSeat
                autoDoorOpen = false
                playerX = seatX
                playerY = seatY
                playerZ = seatZ
                playerHeadingDeg = carHeadingDeg
                playerMoveNorm = 0f
                sitBlend = 1f
            }
            else -> {
                autoDoorSeat = null
                autoDoorOpen = false
                presenceMode = PlayerPresenceMode.IN_CAR
                playerX = seatX
                playerY = seatY
                playerZ = seatZ
                playerHeadingDeg = carHeadingDeg
                playerMoveNorm = 0f
                sitBlend = 1f
            }
        }
    }

    private fun updateExitingCar(dt: Float) {
        boardTimer += dt
        val duration = 1.05f
        val (seatX, seatY, seatZ) = seatWorldPos(boardSeat)
        val (outX, outZ) = doorOutsideWorldPos(boardSeat)
        val outwardHeading = atan2((outX - seatX).toDouble(), (outZ - seatZ).toDouble()).toFloat() * (180f / PI.toFloat())

        when {
            boardTimer < 0.32f -> {
                autoDoorSeat = boardSeat
                autoDoorOpen = true
                playerX = seatX
                playerY = seatY
                playerZ = seatZ
                playerHeadingDeg = carHeadingDeg
                playerMoveNorm = 0f
                sitBlend = 1f
            }
            boardTimer < 0.78f -> {
                val t = smoothStep((boardTimer - 0.32f) / 0.46f)
                autoDoorSeat = boardSeat
                autoDoorOpen = true
                playerX = lerp(seatX, outX, t)
                playerZ = lerp(seatZ, outZ, t)
                playerY = lerp(seatY, 0f, t)
                playerHeadingDeg = lerpAngleDeg(carHeadingDeg, outwardHeading, t)
                playerMoveNorm = lerp(0f, 0.25f, t)
                walkPhase = (walkPhase + dt * 5.8f) % (2f * PI.toFloat())
                sitBlend = 1f - t
            }
            boardTimer < duration -> {
                autoDoorSeat = boardSeat
                autoDoorOpen = false
                playerX = outX
                playerY = 0f
                playerZ = outZ
                playerHeadingDeg = outwardHeading
                playerMoveNorm = 0f
                sitBlend = 0f
            }
            else -> {
                autoDoorSeat = null
                autoDoorOpen = false
                presenceMode = PlayerPresenceMode.ON_FOOT
                playerX = outX
                playerY = 0f
                playerZ = outZ
                playerHeadingDeg = outwardHeading
                playerMoveNorm = 0f
                playerIsRunning = false
                sitBlend = 0f
            }
        }
    }

    private fun seatWorldPos(seat: CarSeat): Triple<Float, Float, Float> {
        val (lx, ly, lz) = when (seat) {
            CarSeat.FRONT_LEFT -> Triple(0.36f, 0.16f, 0.08f)
            CarSeat.FRONT_RIGHT -> Triple(-0.36f, 0.16f, 0.08f)
            CarSeat.REAR_LEFT -> Triple(0.36f, 0.16f, -0.78f)
            CarSeat.REAR_RIGHT -> Triple(-0.36f, 0.16f, -0.78f)
        }
        val rad = carHeadingDeg * (PI.toFloat() / 180f)
        val wx = carX + lx * cos(rad) + lz * sin(rad)
        val wz = carZ - lx * sin(rad) + lz * cos(rad)
        return Triple(wx, ly, wz)
    }

    private fun doorOutsideWorldPos(seat: CarSeat): Pair<Float, Float> {
        val (lx, lz) = when (seat) {
            CarSeat.FRONT_LEFT -> 1.42f to 0.30f
            CarSeat.FRONT_RIGHT -> -1.42f to 0.30f
            CarSeat.REAR_LEFT -> 1.42f to -0.62f
            CarSeat.REAR_RIGHT -> -1.42f to -0.62f
        }
        val rad = carHeadingDeg * (PI.toFloat() / 180f)
        val wx = carX + lx * cos(rad) + lz * sin(rad)
        val wz = carZ - lx * sin(rad) + lz * cos(rad)
        return wx to wz
    }

    private fun updateDrivingPhysics(inputs: DrivingInputs, dt: Float) {
        val cfg = activeAsset?.carConfig
        val accel = cfg?.accelMps2 ?: 16.5f
        val brakeDecel = 26f
        val reverseAccel = 10f
        val maxForward = cfg?.maxForwardMps ?: 36f
        val maxReverse = -12f
        val wheelRadius = cfg?.wheelRadiusM ?: 0.316f

        when {
            inputs.throttle -> {
                carSpeedMps = (carSpeedMps + accel * dt).coerceAtMost(maxForward)
            }
            inputs.brake -> {
                carSpeedMps = if (carSpeedMps > 0.5f) {
                    (carSpeedMps - brakeDecel * dt).coerceAtLeast(0f)
                } else {
                    (carSpeedMps - reverseAccel * dt).coerceAtLeast(maxReverse)
                }
            }
            inputs.handbrake -> {
                val drop = 30f * dt
                carSpeedMps = when {
                    carSpeedMps > drop -> carSpeedMps - drop
                    carSpeedMps < -drop -> carSpeedMps + drop
                    else -> 0f
                }
            }
            else -> {
                // Smooth rolling resistance
                val drag = 4.2f * dt
                carSpeedMps = when {
                    carSpeedMps > drag -> carSpeedMps - drag
                    carSpeedMps < -drag -> carSpeedMps + drag
                    else -> 0f
                }
            }
        }

        // Steering wheel input
        val targetSteer = when {
            inputs.steerLeft && !inputs.steerRight -> 28f
            inputs.steerRight && !inputs.steerLeft -> -28f
            else -> 0f
        }
        steerAngle = lerp(steerAngle, targetSteer, (dt * 10f).coerceIn(0f, 1f))

        // Heading update when moving
        if (abs(carSpeedMps) > 0.15f) {
            val turnStrength = (carSpeedMps / 10f).coerceIn(-1.2f, 1.6f)
            val turnRate = steerAngle * 2.2f * turnStrength * dt
            carHeadingDeg += turnRate
        }

        val rad = carHeadingDeg * (PI.toFloat() / 180f)
        val nextX = (carX + sin(rad) * carSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)
        val nextZ = (carZ + cos(rad) * carSpeedMps * dt).coerceIn(-worldHalfExtent, worldHalfExtent)

        // Simple circle-vs-AABB collision with buildings & trees
        val carRadius = 1.45f
        var blockedX = false
        var blockedZ = false
        for (box in worldColliders) {
            if (nextX + carRadius > box.minX && nextX - carRadius < box.maxX &&
                carZ + carRadius > box.minZ && carZ - carRadius < box.maxZ
            ) {
                blockedX = true
            }
            if (carX + carRadius > box.minX && carX - carRadius < box.maxX &&
                nextZ + carRadius > box.minZ && nextZ - carRadius < box.maxZ
            ) {
                blockedZ = true
            }
        }

        if (!blockedX) carX = nextX else carSpeedMps *= -0.25f
        if (!blockedZ) carZ = nextZ else carSpeedMps *= -0.25f

        // Spin wheels proportional to forward velocity
        val angularDegPerSec = (carSpeedMps / wheelRadius) * (180f / PI.toFloat())
        wheelSpin = (wheelSpin + angularDegPerSec * dt) % 360f

        // Auto-center chase camera gently while driving if user isn't dragging
        if (autoCenterChaseCam && secondsSinceUserDrag > 1.4f && abs(carSpeedMps) > 1.0f) {
            chaseLookOffsetYaw = lerp(chaseLookOffsetYaw, 0f, (dt * 2.8f).coerceIn(0f, 1f))
        }

        // Check checkpoint pickup
        if (checkpointTargets.isNotEmpty()) {
            val cp = checkpointTargets[checkpointIndex]
            val dist = hypot((cp.first - carX).toDouble(), (cp.second - carZ).toDouble())
            if (dist < 3.6) {
                checkpointIndex = (checkpointIndex + 1) % checkpointTargets.size
                checkpointsCollected++
                onCheckpointCollected()
            }
        }
    }

    private fun updateTrafficCars(dt: Float) {
        val limit = 175f
        for (tc in trafficCars) {
            if (tc.axisIsZ) {
                tc.z += tc.direction * tc.speedMps * dt
                if (tc.z > limit) tc.z = -limit
                if (tc.z < -limit) tc.z = limit
            } else {
                tc.x += tc.direction * tc.speedMps * dt
                if (tc.x > limit) tc.x = -limit
                if (tc.x < -limit) tc.x = limit
            }
        }
    }

    private fun updateSharedAnimations(state: GentraCarState, mode: GameScreenMode, dt: Float) {
        val speed = (dt * 7.5f).coerceIn(0f, 1f)
        val doorAnimSpeed = if (mode == GameScreenMode.DRIVING) (dt * 11f).coerceIn(0f, 1f) else speed
        val allowShowroomOpen = mode != GameScreenMode.DRIVING

        val targetFL = when {
            mode == GameScreenMode.DRIVING -> if (autoDoorOpen && autoDoorSeat == CarSeat.FRONT_LEFT) 62f else 0f
            allowShowroomOpen && state.doorFrontLeftOpen -> 60f
            else -> 0f
        }
        val targetFR = when {
            mode == GameScreenMode.DRIVING -> if (autoDoorOpen && autoDoorSeat == CarSeat.FRONT_RIGHT) 62f else 0f
            allowShowroomOpen && state.doorFrontRightOpen -> 60f
            else -> 0f
        }
        val targetRL = when {
            mode == GameScreenMode.DRIVING -> if (autoDoorOpen && autoDoorSeat == CarSeat.REAR_LEFT) 58f else 0f
            allowShowroomOpen && state.doorRearLeftOpen -> 56f
            else -> 0f
        }
        val targetRR = when {
            mode == GameScreenMode.DRIVING -> if (autoDoorOpen && autoDoorSeat == CarSeat.REAR_RIGHT) 58f else 0f
            allowShowroomOpen && state.doorRearRightOpen -> 56f
            else -> 0f
        }

        doorFL = lerp(doorFL, targetFL, doorAnimSpeed)
        doorFR = lerp(doorFR, targetFR, doorAnimSpeed)
        doorRL = lerp(doorRL, targetRL, doorAnimSpeed)
        doorRR = lerp(doorRR, targetRR, doorAnimSpeed)
        hoodAngle = lerp(hoodAngle, if (allowShowroomOpen && state.hoodOpen) 42f else 0f, speed)
        trunkAngle = lerp(trunkAngle, if (allowShowroomOpen && state.trunkOpen) 48f else 0f, speed)
        suspensionDrop = lerp(suspensionDrop, if (state.sportStance) -0.055f else 0f, speed)

        if (mode != GameScreenMode.DRIVING) {
            steerAngle = lerp(steerAngle, state.steeringAngleDeg, speed)
            if (state.wheelsSpinning) {
                wheelSpin = (wheelSpin + dt * 420f) % 360f
            }
            if (state.cameraSnapNonce != lastHandledSnapNonce) {
                lastHandledSnapNonce = state.cameraSnapNonce
                targetYaw = state.activeCameraPreset.yawDeg
                targetPitch = state.activeCameraPreset.pitchDeg
                targetDist = state.activeCameraPreset.distance
            } else if (state.autoOrbit) {
                targetYaw += dt * 16f
            }
            val camSmooth = (dt * 10f).coerceIn(0f, 1f)
            camYaw = lerp(camYaw, targetYaw, camSmooth)
            camPitch = lerp(camPitch, targetPitch, camSmooth)
            camDist = lerp(camDist, targetDist, camSmooth)
        }

        paintR = lerp(paintR, state.selectedPaint.r, speed)
        paintG = lerp(paintG, state.selectedPaint.g, speed)
        paintB = lerp(paintB, state.selectedPaint.b, speed)
        paintMetallic = lerp(paintMetallic, state.selectedPaint.metallic, speed)
        glassAlpha = lerp(glassAlpha, state.tintLevel.alpha, speed)
    }

    private fun enqueueTransparent(
        prim: GpuPrimitiveBuffers,
        matSpec: GltfMaterialSpec,
        modelMatrix: FloatArray
    ) {
        val item = if (transparentQueueCount < transparentQueue.size) {
            transparentQueue[transparentQueueCount]
        } else {
            TransparentDrawItem(prim, matSpec).also { transparentQueue.add(it) }
        }
        val reused = TransparentDrawItem(prim, matSpec, item.modelMatrix)
        System.arraycopy(modelMatrix, 0, reused.modelMatrix, 0, 16)
        transparentQueue[transparentQueueCount] = reused
        transparentQueueCount++
    }

    private fun drawMaterialMesh(
        prim: GpuPrimitiveBuffers,
        modelMatrix: FloatArray,
        mat: GltfMaterialSpec,
        state: GentraCarState,
        hazardBlinkOn: Boolean
    ) {
        var r = mat.r
        var g = mat.g
        var b = mat.b
        var a = mat.a
        var metallic = mat.metallic
        var roughness = mat.roughness
        var emissive = 0f

        when (mat.role) {
            MaterialRole.PAINT_PRIMARY -> {
                r = paintR; g = paintG; b = paintB
                metallic = paintMetallic
                roughness = 0.16f
            }
            MaterialRole.GLASS_WINDOW -> a = glassAlpha
            MaterialRole.HEADLIGHT_EMISSIVE -> emissive = if (state.headlightsOn) 1.55f else 0.05f
            MaterialRole.HEADLIGHT_REFLECTOR -> emissive = if (state.headlightsOn) 0.35f else 0.0f
            MaterialRole.SIGNAL_AMBER -> emissive = if (hazardBlinkOn) 1.45f else 0.04f
            MaterialRole.BRAKE_RED -> {
                emissive = when {
                    state.brakeLightsOn -> 1.50f
                    state.headlightsOn -> 0.45f
                    else -> 0.04f
                }
            }
            MaterialRole.REAR_LAMP -> {
                emissive = when {
                    state.brakeLightsOn -> 1.15f
                    state.headlightsOn -> 0.42f
                    else -> 0.03f
                }
            }
            MaterialRole.INTERIOR_CABIN -> {
                if (state.cabinDomeOn) {
                    r = (r + 0.16f).coerceAtMost(1f)
                    g = (g + 0.14f).coerceAtMost(1f)
                    b = (b + 0.10f).coerceAtMost(1f)
                    emissive = 0.25f
                }
            }
            else -> Unit
        }

        drawBuffer(prim, modelMatrix, r, g, b, a, emissive, metallic, roughness)
    }

    private fun drawBuffer(
        buf: GpuPrimitiveBuffers,
        modelMatrix: FloatArray,
        r: Float, g: Float, b: Float, a: Float,
        emissive: Float,
        metallic: Float,
        roughness: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelMatrix, 1, false, modelMatrix, 0)
        GLES30.glUniform4f(uBaseColor, r, g, b, a)
        GLES30.glUniform1f(uEmissive, emissive)
        GLES30.glUniform1f(uMetallic, metallic)
        GLES30.glUniform1f(uRoughness, roughness)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buf.vbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buf.ebo)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, buf.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun uploadStage(stage: StageMeshData): GpuPrimitiveBuffers =
        uploadBuffers(stage.vertexBuffer, stage.indexBuffer, stage.indexCount, 0)

    private fun uploadGltfAsset(asset: GltfSceneAsset) {
        if (gpuMeshes.isNotEmpty()) {
            val ids = ArrayList<Int>()
            for (mesh in gpuMeshes) {
                for (p in mesh) {
                    ids.add(p.vbo)
                    ids.add(p.ebo)
                }
            }
            val arr = ids.toIntArray()
            GLES30.glDeleteBuffers(arr.size, arr, 0)
            gpuMeshes.clear()
        }

        for (mesh in asset.meshes) {
            val list = mesh.primitives.map { prim ->
                uploadBuffers(prim.vertexBuffer, prim.indexBuffer, prim.indexCount, prim.materialIndex)
            }
            gpuMeshes.add(list)
        }
        activeAsset = asset
    }

    private fun uploadBuffers(
        vb: FloatBuffer,
        ib: IntBuffer,
        indexCount: Int,
        materialIndex: Int
    ): GpuPrimitiveBuffers {
        val ids = IntArray(2)
        GLES30.glGenBuffers(2, ids, 0)
        val vbo = ids[0]
        val ebo = ids[1]

        vb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)

        ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

        return GpuPrimitiveBuffers(vbo, ebo, indexCount, materialIndex)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpAngleDeg(from: Float, to: Float, t: Float): Float {
        var diff = (to - from) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return from + diff * t
    }

    private fun smoothStep(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun createShaderProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPosition;
            layout(location = 1) in vec3 aNormal;
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            out vec3 vWorldPos;
            out vec3 vNormal;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = (uModelMatrix * vec4(aNormal, 0.0)).xyz;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform vec3 uCameraPos;
            uniform vec4 uBaseColor;
            uniform float uEmissive;
            uniform float uMetallic;
            uniform float uRoughness;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            in vec3 vWorldPos;
            in vec3 vNormal;
            out vec4 fragColor;

            void main() {
                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) {
                    N = -N;
                }
                vec3 toCam = uCameraPos - vWorldPos;
                float dist = length(toCam);
                vec3 V = toCam / max(dist, 0.0001);

                vec3 keyDir = normalize(vec3(0.55, 0.85, 0.65));
                vec3 rimDir = normalize(vec3(-0.7, 0.45, -0.6));
                vec3 fillDir = normalize(vec3(0.0, 0.3, -0.8));

                float keyDiff = max(dot(N, keyDir), 0.0);
                float rimDiff = max(dot(N, rimDir), 0.0);
                float fillDiff = max(dot(N, fillDir), 0.0);

                float hemi = 0.5 + 0.5 * N.y;
                vec3 ambient = mix(vec3(0.14, 0.16, 0.21), vec3(0.32, 0.38, 0.48), hemi);

                vec3 diffuseLight = ambient
                    + vec3(1.00, 0.98, 0.95) * keyDiff * 0.95
                    + vec3(0.45, 0.72, 1.00) * rimDiff * 0.42
                    + vec3(0.85, 0.88, 0.95) * fillDiff * 0.25;

                vec3 H = normalize(keyDir + V);
                float shininess = mix(128.0, 12.0, clamp(uRoughness, 0.0, 1.0));
                float spec = pow(max(dot(N, H), 0.0), shininess);
                vec3 specColor = mix(vec3(0.92), uBaseColor.rgb + vec3(0.25), uMetallic);

                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                vec3 envReflect = mix(vec3(0.10, 0.14, 0.20), vec3(0.55, 0.75, 0.95), fresnel) * (0.28 + 0.42 * uMetallic);

                vec3 litColor = uBaseColor.rgb * diffuseLight
                    + specColor * (spec * (1.0 - 0.5 * uRoughness))
                    + envReflect * fresnel
                    + uBaseColor.rgb * uEmissive;

                float fogFactor = clamp(1.0 - exp(-uFogDensity * dist), 0.0, 0.88);
                vec3 finalRgb = mix(litColor, uFogColor, fogFactor * (1.0 - min(uEmissive, 1.0) * 0.6));
                fragColor = vec4(finalRgb, uBaseColor.a);
            }
        """
    }
}
