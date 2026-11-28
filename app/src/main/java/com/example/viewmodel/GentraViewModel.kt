package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GltfSceneParser
import com.example.gl.GltfModelLoader
import com.example.gl.GltfSceneAsset
import com.example.gl.OdamModelLoader
import com.example.gl.OdamSceneAsset
import com.example.model.CameraPreset
import com.example.model.CarId
import com.example.model.CarSeat
import com.example.model.ControlTab
import com.example.model.DrivingInputs
import com.example.model.DrivingTelemetry
import com.example.model.GameProfileState
import com.example.model.GameScreenMode
import com.example.model.GentraCarState
import com.example.model.GentraPaintCatalog
import com.example.model.GltfSceneSummary
import com.example.model.OnFootInputs
import com.example.model.PaintFinish
import com.example.model.PlayerCommand
import com.example.model.WindowTintLevel
import com.example.model.carById
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GentraViewModel(application: Application) : AndroidViewModel(application) {

    private val parser = GltfSceneParser(application.applicationContext)

    private val _carState = MutableStateFlow(GentraCarState())
    val carState: StateFlow<GentraCarState> = _carState.asStateFlow()

    private val _screenMode = MutableStateFlow(GameScreenMode.MAIN_MENU)
    val screenMode: StateFlow<GameScreenMode> = _screenMode.asStateFlow()

    private val _profile = MutableStateFlow(GameProfileState())
    val profile: StateFlow<GameProfileState> = _profile.asStateFlow()

    private val _drivingInputs = MutableStateFlow(DrivingInputs())
    val drivingInputs: StateFlow<DrivingInputs> = _drivingInputs.asStateFlow()

    private val _onFootInputs = MutableStateFlow(OnFootInputs())
    val onFootInputs: StateFlow<OnFootInputs> = _onFootInputs.asStateFlow()

    private val _playerCommand = MutableStateFlow(PlayerCommand())
    val playerCommand: StateFlow<PlayerCommand> = _playerCommand.asStateFlow()

    private val _telemetry = MutableStateFlow(DrivingTelemetry())
    val telemetry: StateFlow<DrivingTelemetry> = _telemetry.asStateFlow()

    private val _sceneSummary = MutableStateFlow<GltfSceneSummary?>(null)
    val sceneSummary: StateFlow<GltfSceneSummary?> = _sceneSummary.asStateFlow()

    private val _gltfAsset = MutableStateFlow<GltfSceneAsset?>(null)
    val gltfAsset: StateFlow<GltfSceneAsset?> = _gltfAsset.asStateFlow()

    private val _odamAsset = MutableStateFlow<OdamSceneAsset?>(null)
    val odamAsset: StateFlow<OdamSceneAsset?> = _odamAsset.asStateFlow()

    private val assetCache = HashMap<CarId, GltfSceneAsset>()
    private val summaryCache = HashMap<CarId, GltfSceneSummary>()
    private var loadJob: Job? = null

    init {
        loadCarAssets(CarId.GENTRA)
        viewModelScope.launch {
            runCatching {
                OdamModelLoader.loadFromAssets(getApplication<Application>().applicationContext)
            }.onSuccess { odam ->
                _odamAsset.value = odam
            }
        }
    }

    private fun loadCarAssets(carId: CarId) {
        val car = carById(carId)
        val cachedSummary = summaryCache[carId]
        val cachedAsset = assetCache[carId]
        if (cachedSummary != null && cachedAsset != null) {
            _sceneSummary.value = cachedSummary
            _gltfAsset.value = cachedAsset
            return
        }

        _gltfAsset.value = null
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            runCatching { parser.loadSceneSummary(car) }
                .onSuccess { summary ->
                    summaryCache[carId] = summary
                    if (_carState.value.selectedCarId == carId) {
                        _sceneSummary.value = summary
                    }
                }
            runCatching {
                GltfModelLoader.loadFromAssets(getApplication<Application>().applicationContext, car)
            }.onSuccess { asset ->
                assetCache[carId] = asset
                if (_carState.value.selectedCarId == carId) {
                    _gltfAsset.value = asset
                }
            }
        }
    }

    fun selectCar(carId: CarId) {
        if (_carState.value.selectedCarId == carId) return
        val car = carById(carId)
        val defaultPaint = GentraPaintCatalog.firstOrNull { it.id == car.defaultPaintId }
            ?: GentraPaintCatalog.first()
        _carState.update {
            it.copy(
                selectedCarId = carId,
                selectedPaint = defaultPaint,
                doorFrontLeftOpen = false,
                doorFrontRightOpen = false,
                doorRearLeftOpen = false,
                doorRearRightOpen = false,
                hoodOpen = false,
                trunkOpen = false,
                wheelsSpinning = false
            )
        }
        loadCarAssets(carId)
    }

    fun navigateTo(mode: GameScreenMode) {
        if (mode == GameScreenMode.DRIVING) {
            _carState.update {
                it.copy(
                    doorFrontLeftOpen = false,
                    doorFrontRightOpen = false,
                    doorRearLeftOpen = false,
                    doorRearRightOpen = false,
                    hoodOpen = false,
                    trunkOpen = false,
                    wheelsSpinning = false
                )
            }
            _drivingInputs.value = DrivingInputs()
            _onFootInputs.value = OnFootInputs()
        }
        _screenMode.value = mode
    }

    fun updateDrivingInputs(transform: (DrivingInputs) -> DrivingInputs) {
        _drivingInputs.update(transform)
    }

    fun updateOnFootInputs(transform: (OnFootInputs) -> OnFootInputs) {
        _onFootInputs.update(transform)
    }

    fun requestEnterCar(seat: CarSeat) {
        _playerCommand.update { PlayerCommand(nonce = it.nonce + 1, enterSeat = seat) }
    }

    fun requestExitCar() {
        _drivingInputs.value = DrivingInputs()
        _playerCommand.update { PlayerCommand(nonce = it.nonce + 1, exitCar = true) }
    }

    fun requestSwitchSeat(seat: CarSeat) {
        _drivingInputs.value = DrivingInputs()
        _playerCommand.update { PlayerCommand(nonce = it.nonce + 1, switchSeat = seat) }
    }

    fun onTelemetryFromRenderer(t: DrivingTelemetry) {
        _telemetry.value = t
    }

    fun onCheckpointReward() {
        _profile.update { it.copy(balanceSom = it.balanceSom + 5000L) }
    }

    fun updatePlayerName(name: String) {
        val cleaned = name.trim().take(16).uppercase().ifEmpty { "BUNYODJON" }
        _profile.update { it.copy(playerName = cleaned) }
    }

    fun toggleAiTraffic() {
        _profile.update { it.copy(aiTrafficEnabled = !it.aiTrafficEnabled) }
    }

    fun toggleAutoCenterChaseCam() {
        _profile.update { it.copy(autoCenterChaseCam = !it.autoCenterChaseCam) }
    }

    fun selectTab(tab: ControlTab) {
        _carState.update { it.copy(activeTab = tab) }
    }

    fun selectPaint(paint: PaintFinish) {
        _carState.update { it.copy(selectedPaint = paint) }
    }

    fun selectTint(tint: WindowTintLevel) {
        _carState.update { it.copy(tintLevel = tint) }
    }

    fun toggleFrontLeftDoor() {
        _carState.update { it.copy(doorFrontLeftOpen = !it.doorFrontLeftOpen) }
    }

    fun toggleFrontRightDoor() {
        _carState.update { it.copy(doorFrontRightOpen = !it.doorFrontRightOpen) }
    }

    fun toggleRearLeftDoor() {
        _carState.update { it.copy(doorRearLeftOpen = !it.doorRearLeftOpen) }
    }

    fun toggleRearRightDoor() {
        _carState.update { it.copy(doorRearRightOpen = !it.doorRearRightOpen) }
    }

    fun toggleHood() {
        _carState.update { it.copy(hoodOpen = !it.hoodOpen) }
    }

    fun toggleTrunk() {
        _carState.update { it.copy(trunkOpen = !it.trunkOpen) }
    }

    fun setAllPanelsOpen(open: Boolean) {
        _carState.update {
            it.copy(
                doorFrontLeftOpen = open,
                doorFrontRightOpen = open,
                doorRearLeftOpen = open,
                doorRearRightOpen = open,
                hoodOpen = open,
                trunkOpen = open
            )
        }
    }

    fun toggleHeadlights() {
        _carState.update { it.copy(headlightsOn = !it.headlightsOn) }
    }

    fun toggleHazards() {
        _carState.update { it.copy(hazardsOn = !it.hazardsOn) }
    }

    fun toggleBrakeLights() {
        _carState.update { it.copy(brakeLightsOn = !it.brakeLightsOn) }
    }

    fun toggleCabinDome() {
        _carState.update { it.copy(cabinDomeOn = !it.cabinDomeOn) }
    }

    fun toggleWheelsSpinning() {
        _carState.update { it.copy(wheelsSpinning = !it.wheelsSpinning) }
    }

    fun setSteeringAngle(angleDeg: Float) {
        _carState.update { it.copy(steeringAngleDeg = angleDeg.coerceIn(-30f, 30f)) }
    }

    fun toggleSportStance() {
        _carState.update { it.copy(sportStance = !it.sportStance) }
    }

    fun toggleAutoOrbit() {
        _carState.update { it.copy(autoOrbit = !it.autoOrbit) }
    }

    fun onUserCameraGesture() {
        _carState.update {
            if (it.autoOrbit) it.copy(autoOrbit = false) else it
        }
    }

    fun selectCameraPreset(preset: CameraPreset) {
        _carState.update {
            it.copy(
                activeCameraPreset = preset,
                cameraSnapNonce = it.cameraSnapNonce + 1,
                autoOrbit = false
            )
        }
    }

    fun resetShowroom() {
        _carState.update {
            GentraCarState(
                selectedCarId = it.selectedCarId,
                selectedPaint = it.selectedPaint,
                activeTab = it.activeTab,
                cameraSnapNonce = it.cameraSnapNonce + 1
            )
        }
    }
}
