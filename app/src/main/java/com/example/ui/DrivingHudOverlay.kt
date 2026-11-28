package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CarSeat
import com.example.model.DrivingTelemetry
import com.example.model.GameProfileState
import com.example.model.GentraCarState
import com.example.model.PlayerPresenceMode
import com.example.ui.theme.BrakeRuby
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ShowroomObsidian
import com.example.ui.theme.ShowroomSurface
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SubtleBorder
import com.example.viewmodel.GentraViewModel
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun DrivingHudOverlay(
    profile: GameProfileState,
    carState: GentraCarState,
    telemetry: DrivingTelemetry,
    viewModel: GentraViewModel,
    onExitToMenu: () -> Unit,
    onResetCamera: () -> Unit
) {
    BackHandler {
        onExitToMenu()
    }

    val presence = telemetry.presenceMode
    val isInCar = presence == PlayerPresenceMode.IN_CAR
    val isOnFoot = presence == PlayerPresenceMode.ON_FOOT
    val isDriver = isInCar && telemetry.currentSeat == CarSeat.FRONT_LEFT

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top HUD Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Menu exit, camera reset, lights (in car), and Exit Car button
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudCircleButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = "Bosh Menyu",
                    active = false,
                    accent = ChromeSilver,
                    onClick = onExitToMenu,
                    modifier = Modifier.testTag("driving_exit_menu")
                )
                HudCircleButton(
                    icon = Icons.Filled.CenterFocusStrong,
                    description = "Kamerani to'g'rilash",
                    active = false,
                    accent = ElectricCyan,
                    onClick = onResetCamera,
                    modifier = Modifier.testTag("driving_reset_camera")
                )
                if (isInCar) {
                    HudCircleButton(
                        icon = Icons.Filled.Highlight,
                        description = "Faralar",
                        active = carState.headlightsOn,
                        accent = ElectricCyan,
                        onClick = viewModel::toggleHeadlights,
                        modifier = Modifier.testTag("driving_headlights")
                    )
                    HudCircleButton(
                        icon = Icons.Filled.Warning,
                        description = "Avariyka",
                        active = carState.hazardsOn,
                        accent = SignalAmber,
                        onClick = viewModel::toggleHazards,
                        modifier = Modifier.testTag("driving_hazards")
                    )
                    HudActionPill(
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        label = "Tushish",
                        accent = SignalAmber,
                        onClick = viewModel::requestExitCar,
                        modifier = Modifier.testTag("hud_exit_car_button")
                    )
                }
            }

            // Center: Telemetry pill adapting to On-Foot vs Boarding vs In-Car
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ShowroomObsidian.copy(alpha = 0.80f),
                modifier = Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (presence) {
                        PlayerPresenceMode.IN_CAR -> {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = telemetry.speedKmh.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ChromeSilver
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "km/h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlate,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan.copy(alpha = 0.22f))
                                    .border(1.dp, ElectricCyan, CircleShape)
                            ) {
                                Text(
                                    text = telemetry.gear,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = ElectricCyan
                                )
                            }

                            Text(
                                text = telemetry.currentSeat.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ElectricCyan
                            )
                        }

                        PlayerPresenceMode.ON_FOOT -> {
                            Icon(
                                imageVector = if (telemetry.isRunning) {
                                    Icons.AutoMirrored.Filled.DirectionsRun
                                } else {
                                    Icons.AutoMirrored.Filled.DirectionsWalk
                                },
                                contentDescription = null,
                                tint = if (telemetry.isRunning) SignalAmber else ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = when {
                                    telemetry.isRunning -> "Yugurmoqda • ${telemetry.playerSpeedKmh} km/h"
                                    telemetry.playerSpeedKmh > 0 -> "Sekin yurish • ${telemetry.playerSpeedKmh} km/h"
                                    else -> "Piyoda sayr"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ChromeSilver
                            )
                        }

                        PlayerPresenceMode.ENTERING_CAR -> {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${telemetry.currentSeat.shortLabel} eshigi ochilmoqda...",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ElectricCyan
                            )
                        }

                        PlayerPresenceMode.EXITING_CAR -> {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                tint = SignalAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Moshinadan tushilmoqda...",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SignalAmber
                            )
                        }
                    }

                    Text(
                        text = "Nishon: ${telemetry.checkpointDistanceMeters} m",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFACC15)
                    )
                }
            }

            // Right: Balance pill
            BalancePill(balanceSom = profile.balanceSom)
        }

        // Secondary Top Row when IN_CAR: 4-seat switcher inside the car
        if (isInCar) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ShowroomObsidian.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CarSeat.entries.forEach { seat ->
                        val selected = telemetry.currentSeat == seat
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) ElectricCyan.copy(alpha = 0.25f) else ShowroomSurface.copy(alpha = 0.8f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (selected) ElectricCyan else SubtleBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { viewModel.requestSwitchSeat(seat) }
                                .testTag("switch_seat_${seat.name.lowercase()}")
                        ) {
                            Text(
                                text = seat.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) ElectricCyan else ChromeSilver,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Controls based on PresenceMode
        if (isOnFoot) {
            // Bottom-left: Analog Joystick (tilting slightly = slow walk, full tilt = fast run)
            Column(
                modifier = Modifier.align(Alignment.BottomStart),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VirtualJoystick(
                    onMove = { mx, my ->
                        viewModel.updateOnFootInputs { it.copy(moveX = mx, moveY = my) }
                    },
                    modifier = Modifier.testTag("onfoot_joystick")
                )
                Text(
                    text = "Sekin / Tez yurish",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlate
                )
            }

            // Bottom-right: Sprint hold button + 4-Seat Car Boarding Grid when near the car
            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                if (telemetry.nearCar) {
                    CarSeatBoardingPanel(
                        onSelectSeat = { seat -> viewModel.requestEnterCar(seat) }
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ShowroomObsidian.copy(alpha = 0.78f),
                        modifier = Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = MutedSlate,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Moshina: ${telemetry.distanceToCarMeters.roundToInt()} m",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChromeSilver
                            )
                        }
                    }
                }

                HoldControlButton(
                    label = "YUGURISH",
                    icon = Icons.AutoMirrored.Filled.DirectionsRun,
                    accentColor = SignalAmber,
                    widthDp = 90,
                    heightDp = 90,
                    onPressChanged = { pressed ->
                        viewModel.updateOnFootInputs { it.copy(sprint = pressed) }
                    },
                    modifier = Modifier.testTag("onfoot_sprint_button")
                )
            }
        } else if (isDriver) {
            // Driver Controls: Steering + Pedals
            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoldControlButton(
                    label = "CHAP",
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    accentColor = ElectricCyan,
                    widthDp = 82,
                    heightDp = 76,
                    onPressChanged = { pressed ->
                        viewModel.updateDrivingInputs { it.copy(steerLeft = pressed) }
                    },
                    modifier = Modifier.testTag("drive_steer_left")
                )
                HoldControlButton(
                    label = "O'NG",
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    accentColor = ElectricCyan,
                    widthDp = 82,
                    heightDp = 76,
                    onPressChanged = { pressed ->
                        viewModel.updateDrivingInputs { it.copy(steerRight = pressed) }
                    },
                    modifier = Modifier.testTag("drive_steer_right")
                )
            }

            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                HoldControlButton(
                    label = "P",
                    icon = null,
                    accentColor = SignalAmber,
                    widthDp = 58,
                    heightDp = 58,
                    onPressChanged = { pressed ->
                        viewModel.updateDrivingInputs { it.copy(handbrake = pressed) }
                    },
                    modifier = Modifier.testTag("drive_handbrake")
                )
                HoldControlButton(
                    label = "TORMOZ",
                    icon = Icons.Filled.Stop,
                    accentColor = BrakeRuby,
                    widthDp = 82,
                    heightDp = 76,
                    onPressChanged = { pressed ->
                        viewModel.updateDrivingInputs { it.copy(brake = pressed) }
                    },
                    modifier = Modifier.testTag("drive_brake")
                )
                HoldControlButton(
                    label = "GAZ",
                    icon = Icons.Filled.ArrowUpward,
                    accentColor = Color(0xFF22C55E),
                    widthDp = 86,
                    heightDp = 96,
                    onPressChanged = { pressed ->
                        viewModel.updateDrivingInputs { it.copy(throttle = pressed) }
                    },
                    modifier = Modifier.testTag("drive_gas")
                )
            }
        } else if (isInCar) {
            // Passenger seat bottom card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ShowroomObsidian.copy(alpha = 0.84f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AirlineSeatReclineNormal,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Yo'lovchi o'rindig'i (${telemetry.currentSeat.label})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = ChromeSilver
                        )
                        Text(
                            text = "Haydash uchun Old chap (Rul)ga o'ting",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                    }
                    HudActionPill(
                        icon = Icons.Filled.DirectionsCar,
                        label = "Rulga o'tish",
                        accent = ElectricCyan,
                        onClick = { viewModel.requestSwitchSeat(CarSeat.FRONT_LEFT) },
                        modifier = Modifier.testTag("passenger_to_driver_button")
                    )
                    HudActionPill(
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        label = "Tushish",
                        accent = SignalAmber,
                        onClick = viewModel::requestExitCar,
                        modifier = Modifier.testTag("passenger_exit_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun CarSeatBoardingPanel(
    onSelectSeat: (CarSeat) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomObsidian.copy(alpha = 0.85f),
        modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Moshinaga o'tirish",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = ElectricCyan
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SeatChoiceChip(
                    seat = CarSeat.FRONT_LEFT,
                    highlighted = true,
                    onClick = { onSelectSeat(CarSeat.FRONT_LEFT) }
                )
                SeatChoiceChip(
                    seat = CarSeat.FRONT_RIGHT,
                    highlighted = false,
                    onClick = { onSelectSeat(CarSeat.FRONT_RIGHT) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SeatChoiceChip(
                    seat = CarSeat.REAR_LEFT,
                    highlighted = false,
                    onClick = { onSelectSeat(CarSeat.REAR_LEFT) }
                )
                SeatChoiceChip(
                    seat = CarSeat.REAR_RIGHT,
                    highlighted = false,
                    onClick = { onSelectSeat(CarSeat.REAR_RIGHT) }
                )
            }
        }
    }
}

@Composable
private fun SeatChoiceChip(
    seat: CarSeat,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val accent = if (highlighted) Color(0xFF22C55E) else ElectricCyan
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.16f),
        modifier = Modifier
            .width(108.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("board_seat_${seat.name.lowercase()}")
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = seat.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ChromeSilver
            )
        }
    }
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffsetX by remember { mutableFloatStateOf(0f) }
    var knobOffsetY by remember { mutableFloatStateOf(0f) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(136.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                val maxRadius = (size.width / 2f) * 0.72f
                val center = Offset(size.width / 2f, size.height / 2f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    active = true

                    fun updateFromPos(pos: Offset) {
                        var dx = pos.x - center.x
                        var dy = pos.y - center.y
                        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        if (dist > maxRadius && dist > 0.001f) {
                            dx = dx / dist * maxRadius
                            dy = dy / dist * maxRadius
                        }
                        knobOffsetX = dx
                        knobOffsetY = dy
                        onMove(
                            (dx / maxRadius).coerceIn(-1f, 1f),
                            (-dy / maxRadius).coerceIn(-1f, 1f)
                        )
                    }

                    updateFromPos(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        updateFromPos(change.position)
                    }
                    active = false
                    knobOffsetX = 0f
                    knobOffsetY = 0f
                    onMove(0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            // Outer base
            drawCircle(
                color = ShowroomObsidian.copy(alpha = 0.72f),
                radius = r - 2f,
                center = c
            )
            drawCircle(
                color = if (active) ElectricCyan else SubtleBorder,
                radius = r - 2f,
                center = c,
                style = Stroke(width = 3f)
            )
            // Inner slow-walk ring guide (~72% threshold)
            drawCircle(
                color = ElectricCyan.copy(alpha = 0.25f),
                radius = r * 0.52f,
                center = c,
                style = Stroke(width = 2f)
            )
            // Thumb knob
            val mag = hypot(knobOffsetX.toDouble(), knobOffsetY.toDouble()).toFloat() / (r * 0.72f).coerceAtLeast(1f)
            val knobColor = when {
                !active -> ChromeSilver.copy(alpha = 0.78f)
                mag > 0.72f -> SignalAmber
                else -> ElectricCyan
            }
            val knobPos = Offset(c.x + knobOffsetX, c.y + knobOffsetY)
            drawCircle(
                color = knobColor.copy(alpha = 0.30f),
                radius = 28.dp.toPx(),
                center = knobPos
            )
            drawCircle(
                color = knobColor,
                radius = 20.dp.toPx(),
                center = knobPos
            )
        }
    }
}

@Composable
private fun HudActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.20f),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, accent, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = ChromeSilver
            )
        }
    }
}

@Composable
private fun HoldControlButton(
    label: String,
    icon: ImageVector?,
    accentColor: Color,
    widthDp: Int,
    heightDp: Int,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isPressed) accentColor.copy(alpha = 0.36f) else ShowroomObsidian.copy(alpha = 0.72f),
        modifier = modifier
            .size(width = widthDp.dp, height = heightDp.dp)
            .border(
                width = if (isPressed) 2.5.dp else 1.5.dp,
                color = if (isPressed) accentColor else accentColor.copy(alpha = 0.65f),
                shape = RoundedCornerShape(18.dp)
            )
            .clip(RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    onPressChanged(true)
                    waitForUpOrCancellation()
                    isPressed = false
                    onPressChanged(false)
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isPressed) Color.White else accentColor,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isPressed) Color.White else ChromeSilver
            )
        }
    }
}

@Composable
private fun HudCircleButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (active) accent.copy(alpha = 0.25f) else ShowroomSurface.copy(alpha = 0.82f),
        modifier = modifier
            .size(48.dp)
            .border(1.dp, if (active) accent else SubtleBorder, CircleShape)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (active) accent else ChromeSilver
            )
        }
    }
}
