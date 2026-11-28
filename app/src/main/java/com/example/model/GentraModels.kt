package com.example.model

import androidx.compose.ui.graphics.Color

data class PaintFinish(
    val id: String,
    val name: String,
    val localName: String,
    val color: Color,
    val r: Float,
    val g: Float,
    val b: Float,
    val metallic: Float
)

val GentraPaintCatalog = listOf(
    PaintFinish(
        id = "summit_white",
        name = "Oq (Summit White)",
        localName = "Oq",
        color = Color(0xFFF1F5F9),
        r = 0.93f, g = 0.95f, b = 0.97f,
        metallic = 0.25f
    ),
    PaintFinish(
        id = "black_sapphire",
        name = "Qora (Black Sapphire)",
        localName = "Qora",
        color = Color(0xFF141820),
        r = 0.08f, g = 0.09f, b = 0.12f,
        metallic = 0.65f
    ),
    PaintFinish(
        id = "satin_steel",
        name = "Mokriy Asfalt",
        localName = "Mokriy Asfalt",
        color = Color(0xFF475569),
        r = 0.28f, g = 0.33f, b = 0.41f,
        metallic = 0.72f
    ),
    PaintFinish(
        id = "switchblade_silver",
        name = "Kumush (Silver)",
        localName = "Kumush",
        color = Color(0xFFCBD5E1),
        r = 0.76f, g = 0.80f, b = 0.84f,
        metallic = 0.80f
    ),
    PaintFinish(
        id = "neon_lime",
        name = "Neon Yashil",
        localName = "Neon Lime",
        color = Color(0xFFC5F82A),
        r = 0.76f, g = 0.96f, b = 0.18f,
        metallic = 0.35f
    ),
    PaintFinish(
        id = "midnight_blue",
        name = "Ko'k (Midnight Blue)",
        localName = "Ko'k",
        color = Color(0xFF1E3A5F),
        r = 0.12f, g = 0.24f, b = 0.40f,
        metallic = 0.70f
    ),
    PaintFinish(
        id = "velvet_burgundy",
        name = "Olcha (Velvet Maroon)",
        localName = "Olcha",
        color = Color(0xFF6B1D2F),
        r = 0.44f, g = 0.11f, b = 0.19f,
        metallic = 0.68f
    )
)

enum class WindowTintLevel(val label: String, val alpha: Float) {
    CLEAR("Ochiq", 0.32f),
    FACTORY("Zavod", 0.56f),
    DARK("Tonirovka", 0.88f)
}

enum class CameraPreset(
    val yawDeg: Float,
    val pitchDeg: Float,
    val distance: Float
) {
    HERO(yawDeg = -34f, pitchDeg = 19f, distance = 4.9f),
    FRONT(yawDeg = 0f, pitchDeg = 12f, distance = 4.6f),
    SIDE(yawDeg = 90f, pitchDeg = 10f, distance = 5.2f),
    REAR(yawDeg = 180f, pitchDeg = 14f, distance = 4.7f),
    TOP(yawDeg = -34f, pitchDeg = 68f, distance = 5.8f)
}

enum class ControlTab {
    PAINT,
    DOORS,
    LIGHTS,
    DRIVE
}

enum class GameScreenMode {
    MAIN_MENU,
    AVTOSALON,
    TUNING,
    MULTIPLAYER,
    SETTINGS,
    DRIVING
}

enum class CarSeat(val label: String, val shortLabel: String) {
    FRONT_LEFT("Old chap (Rul)", "Old chap"),
    FRONT_RIGHT("Old o'ng", "Old o'ng"),
    REAR_LEFT("Orqa chap", "Orqa chap"),
    REAR_RIGHT("Orqa o'ng", "Orqa o'ng")
}

enum class PlayerPresenceMode {
    ON_FOOT,
    ENTERING_CAR,
    IN_CAR,
    EXITING_CAR
}

data class OnFootInputs(
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val sprint: Boolean = false
)

data class PlayerCommand(
    val nonce: Int = 0,
    val enterSeat: CarSeat? = null,
    val exitCar: Boolean = false,
    val switchSeat: CarSeat? = null
)

data class DrivingInputs(
    val throttle: Boolean = false,
    val brake: Boolean = false,
    val steerLeft: Boolean = false,
    val steerRight: Boolean = false,
    val handbrake: Boolean = false
)

data class DrivingTelemetry(
    val speedKmh: Int = 0,
    val gear: String = "P",
    val checkpointDistanceMeters: Int = 0,
    val checkpointsCollected: Int = 0,
    val carX: Float = 0f,
    val carZ: Float = 0f,
    val presenceMode: PlayerPresenceMode = PlayerPresenceMode.ON_FOOT,
    val currentSeat: CarSeat = CarSeat.FRONT_LEFT,
    val distanceToCarMeters: Float = 1.8f,
    val nearCar: Boolean = true,
    val playerSpeedKmh: Int = 0,
    val isRunning: Boolean = false
)

data class GameProfileState(
    val playerName: String = "BUNYODJON",
    val balanceSom: Long = 90000L,
    val aiTrafficEnabled: Boolean = true,
    val autoCenterChaseCam: Boolean = true
)

enum class CarId {
    GENTRA,
    MALIBU
}

data class CarCatalogItem(
    val id: CarId,
    val brand: String,
    val displayName: String,
    val shortName: String,
    val engineSpec: String,
    val assetDir: String,
    val supportsDoors: Boolean,
    val rootScale: Float,
    val rootOffsetY: Float,
    val rootOffsetZ: Float,
    val rootYawDeg: Float,
    val maxForwardMps: Float,
    val accelMps2: Float,
    val wheelRadiusM: Float,
    val defaultPaintId: String
)

val CarCatalog = listOf(
    CarCatalogItem(
        id = CarId.GENTRA,
        brand = "CHEVROLET",
        displayName = "Chevrolet Gentra 1.5 DOHC",
        shortName = "Gentra",
        engineSpec = "1.5L DOHC • 107 ot kuchi • Mexanik/Avtomat",
        assetDir = "",
        supportsDoors = true,
        rootScale = 1.0f,
        rootOffsetY = 0.693f,
        rootOffsetZ = -0.143f,
        rootYawDeg = 180f,
        maxForwardMps = 36f,
        accelMps2 = 16.5f,
        wheelRadiusM = 0.316f,
        defaultPaintId = "summit_white"
    ),
    CarCatalogItem(
        id = CarId.MALIBU,
        brand = "CHEVROLET",
        displayName = "2019 Chevrolet Malibu Premier",
        shortName = "Malibu",
        engineSpec = "2.0L Turbo • 250 ot kuchi • 9-Avtomat",
        assetDir = "moshina2",
        supportsDoors = true,
        rootScale = 37.45f,
        rootOffsetY = -0.091f,
        rootOffsetZ = -0.3235f,
        rootYawDeg = 0f,
        maxForwardMps = 48f,
        accelMps2 = 21.5f,
        wheelRadiusM = 0.35f,
        defaultPaintId = "black_sapphire"
    )
)

fun carById(id: CarId): CarCatalogItem =
    CarCatalog.firstOrNull { it.id == id } ?: CarCatalog.first()

data class GentraCarState(
    val selectedCarId: CarId = CarId.GENTRA,
    val selectedPaint: PaintFinish = GentraPaintCatalog.first(),
    val tintLevel: WindowTintLevel = WindowTintLevel.FACTORY,
    val doorFrontLeftOpen: Boolean = false,
    val doorFrontRightOpen: Boolean = false,
    val doorRearLeftOpen: Boolean = false,
    val doorRearRightOpen: Boolean = false,
    val hoodOpen: Boolean = false,
    val trunkOpen: Boolean = false,
    val headlightsOn: Boolean = true,
    val hazardsOn: Boolean = false,
    val brakeLightsOn: Boolean = false,
    val cabinDomeOn: Boolean = false,
    val wheelsSpinning: Boolean = false,
    val steeringAngleDeg: Float = 0f,
    val sportStance: Boolean = false,
    val autoOrbit: Boolean = false,
    val activeCameraPreset: CameraPreset = CameraPreset.HERO,
    val cameraSnapNonce: Int = 0,
    val activeTab: ControlTab = ControlTab.PAINT
) {
    val anyDoorOrPanelOpen: Boolean
        get() = doorFrontLeftOpen || doorFrontRightOpen ||
            doorRearLeftOpen || doorRearRightOpen || hoodOpen || trunkOpen
}

data class GltfMaterialItem(
    val name: String,
    val baseColorHex: String,
    val alphaMode: String
)

data class GltfSceneSummary(
    val carName: String,
    val gltfVersion: String,
    val generator: String,
    val bufferUri: String,
    val bufferByteLength: Long,
    val binaryPresentInAssets: Boolean,
    val meshCount: Int,
    val nodeCount: Int,
    val materialCount: Int,
    val totalVertices: Long,
    val totalIndices: Long,
    val topLevelParts: List<String>,
    val materials: List<GltfMaterialItem>,
    val licenseText: String
)
