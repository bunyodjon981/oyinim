package com.example.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import com.example.model.DrivingInputs
import com.example.model.DrivingTelemetry
import com.example.model.GameScreenMode
import com.example.model.GentraCarState
import com.example.model.OnFootInputs
import com.example.model.PlayerCommand

@SuppressLint("ViewConstructor")
class GentraGLSurfaceView(
    context: Context,
    private val onUserCameraInteract: () -> Unit,
    onTelemetryUpdate: (DrivingTelemetry) -> Unit,
    onCheckpointCollected: () -> Unit
) : GLSurfaceView(context) {

    private val gentraRenderer = GentraRenderer(
        onTelemetryUpdate = onTelemetryUpdate,
        onCheckpointCollected = onCheckpointCollected
    )
    private var previousX = 0f
    private var previousY = 0f
    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                onUserCameraInteract()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                gentraRenderer.scaleCameraDistance(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        setRenderer(gentraRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun updateScene(
        state: GentraCarState,
        mode: GameScreenMode,
        drivingInputs: DrivingInputs,
        onFootInputs: OnFootInputs,
        playerCommand: PlayerCommand,
        aiTrafficEnabled: Boolean,
        autoCenterChaseCam: Boolean,
        asset: GltfSceneAsset?,
        odamAsset: OdamSceneAsset?
    ) {
        gentraRenderer.targetState = state
        gentraRenderer.screenMode = mode
        gentraRenderer.drivingInputs = drivingInputs
        gentraRenderer.onFootInputs = onFootInputs
        gentraRenderer.latestPlayerCommand = playerCommand
        gentraRenderer.aiTrafficEnabled = aiTrafficEnabled
        gentraRenderer.autoCenterChaseCam = autoCenterChaseCam
        if (asset != null && gentraRenderer.pendingAsset !== asset) {
            gentraRenderer.pendingAsset = asset
        }
        if (odamAsset != null && gentraRenderer.pendingOdamAsset !== odamAsset) {
            gentraRenderer.pendingOdamAsset = odamAsset
        }
    }

    fun resetDrivingCamera() {
        gentraRenderer.resetDrivingCamera()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && event.pointerCount == 1) {
                    val dx = event.x - previousX
                    val dy = event.y - previousY
                    if (kotlin.math.abs(dx) > 1f || kotlin.math.abs(dy) > 1f) {
                        onUserCameraInteract()
                        gentraRenderer.addCameraDrag(
                            deltaYawDeg = -dx * 0.35f,
                            deltaPitchDeg = dy * 0.25f
                        )
                    }
                    previousX = event.x
                    previousY = event.y
                }
            }
        }
        return true
    }
}
