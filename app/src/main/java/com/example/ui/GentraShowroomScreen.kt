package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gl.GentraGLSurfaceView
import com.example.model.GameScreenMode
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ShowroomObsidian
import com.example.ui.theme.ShowroomSurface
import com.example.ui.theme.SubtleBorder
import com.example.viewmodel.GentraViewModel

@Composable
fun GentraShowroomScreen(
    viewModel: GentraViewModel
) {
    val carState by viewModel.carState.collectAsStateWithLifecycle()
    val screenMode by viewModel.screenMode.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val drivingInputs by viewModel.drivingInputs.collectAsStateWithLifecycle()
    val onFootInputs by viewModel.onFootInputs.collectAsStateWithLifecycle()
    val playerCommand by viewModel.playerCommand.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val sceneSummary by viewModel.sceneSummary.collectAsStateWithLifecycle()
    val gltfAsset by viewModel.gltfAsset.collectAsStateWithLifecycle()
    val odamAsset by viewModel.odamAsset.collectAsStateWithLifecycle()
    var showInspector by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glView = remember(context) {
        GentraGLSurfaceView(
            context = context,
            onUserCameraInteract = { viewModel.onUserCameraGesture() },
            onTelemetryUpdate = { t -> viewModel.onTelemetryFromRenderer(t) },
            onCheckpointCollected = { viewModel.onCheckpointReward() }
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ShowroomObsidian)
    ) {
        // Full-bleed 3D OpenGL ES 3.0 Gentra Showroom & Open Driving World
        AndroidView(
            factory = { glView },
            update = { view ->
                view.updateScene(
                    state = carState,
                    mode = screenMode,
                    drivingInputs = drivingInputs,
                    onFootInputs = onFootInputs,
                    playerCommand = playerCommand,
                    aiTrafficEnabled = profile.aiTrafficEnabled,
                    autoCenterChaseCam = profile.autoCenterChaseCam,
                    asset = gltfAsset,
                    odamAsset = odamAsset
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("gentra_3d_viewport")
        )

        if (gltfAsset == null) {
            val activeCar = com.example.model.carById(carState.selectedCarId)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ShowroomSurface.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            ) {
                Text(
                    text = "${activeCar.shortName} 3D yuklanmoqda...",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }

        if (screenMode == GameScreenMode.DRIVING) {
            DrivingHudOverlay(
                profile = profile,
                carState = carState,
                telemetry = telemetry,
                viewModel = viewModel,
                onExitToMenu = { viewModel.navigateTo(GameScreenMode.MAIN_MENU) },
                onResetCamera = { glView.resetDrivingCamera() }
            )
        } else {
            MainMenuOverlay(
                mode = screenMode,
                profile = profile,
                carState = carState,
                viewModel = viewModel,
                onOpenInspector = { showInspector = true }
            )
        }
    }

    if (showInspector) {
        GltfInspectorSheet(
            summary = sceneSummary,
            onDismiss = { showInspector = false }
        )
    }
}
