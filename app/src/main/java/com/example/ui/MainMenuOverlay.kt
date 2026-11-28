package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CameraPreset
import com.example.model.CarCatalog
import com.example.model.CarId
import com.example.model.GameProfileState
import com.example.model.GameScreenMode
import com.example.model.GentraCarState
import com.example.model.GentraPaintCatalog
import com.example.model.WindowTintLevel
import com.example.model.carById
import com.example.ui.theme.BrakeRuby
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ShowroomObsidian
import com.example.ui.theme.ShowroomSurface
import com.example.ui.theme.ShowroomSurfaceElevated
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SubtleBorder
import com.example.viewmodel.GentraViewModel

private val MenuPlayYellow = Color(0xFFFACC15)
private val MenuDealershipGreen = Color(0xFF22C55E)
private val MenuTuningCyan = Color(0xFF38BDF8)
private val MenuMultiplayerBlue = Color(0xFF3B82F6)
private val MenuSettingsMagenta = Color(0xFFEC4899)

@Composable
fun MainMenuOverlay(
    mode: GameScreenMode,
    profile: GameProfileState,
    carState: GentraCarState,
    viewModel: GentraViewModel,
    onOpenInspector: () -> Unit
) {
    if (mode != GameScreenMode.MAIN_MENU) {
        BackHandler {
            viewModel.navigateTo(GameScreenMode.MAIN_MENU)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top HUD row matching screenshot: Profile Pill (left) + Balans Pill (right)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mode == GameScreenMode.MAIN_MENU) {
                PlayerProfilePill(
                    playerName = profile.playerName,
                    onClick = { viewModel.navigateTo(GameScreenMode.SETTINGS) }
                )
            } else {
                SubModeBackHeader(
                    mode = mode,
                    selectedCarId = carState.selectedCarId,
                    onBack = { viewModel.navigateTo(GameScreenMode.MAIN_MENU) },
                    onToggleAutoOrbit = viewModel::toggleAutoOrbit,
                    autoOrbit = carState.autoOrbit,
                    onOpenInspector = onOpenInspector
                )
            }

            BalancePill(balanceSom = profile.balanceSom)
        }

        when (mode) {
            GameScreenMode.MAIN_MENU -> {
                // Bottom 5 action buttons matching the screenshot exactly
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MenuActionTile(
                        label = stringResource(R.string.menu_play),
                        icon = Icons.Filled.PlayArrow,
                        accentColor = MenuPlayYellow,
                        onClick = { viewModel.navigateTo(GameScreenMode.DRIVING) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_play_button")
                    )
                    MenuActionTile(
                        label = stringResource(R.string.menu_dealership),
                        icon = Icons.Filled.Home,
                        accentColor = MenuDealershipGreen,
                        onClick = { viewModel.navigateTo(GameScreenMode.AVTOSALON) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_avtosalon_button")
                    )
                    MenuActionTile(
                        label = stringResource(R.string.menu_tuning),
                        icon = Icons.Filled.AutoAwesome,
                        accentColor = MenuTuningCyan,
                        onClick = { viewModel.navigateTo(GameScreenMode.TUNING) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_tuning_button")
                    )
                    MenuActionTile(
                        label = stringResource(R.string.menu_multiplayer),
                        icon = Icons.Filled.Group,
                        accentColor = MenuMultiplayerBlue,
                        onClick = { viewModel.navigateTo(GameScreenMode.MULTIPLAYER) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_multiplayer_button")
                    )
                    MenuActionTile(
                        label = stringResource(R.string.menu_settings),
                        icon = Icons.Filled.Settings,
                        accentColor = MenuSettingsMagenta,
                        onClick = { viewModel.navigateTo(GameScreenMode.SETTINGS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_settings_button")
                    )
                }
            }

            GameScreenMode.AVTOSALON -> {
                AvtosalonSidePanel(
                    carState = carState,
                    viewModel = viewModel,
                    onStartDriving = { viewModel.navigateTo(GameScreenMode.DRIVING) },
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }

            GameScreenMode.TUNING -> {
                TuningSidePanel(
                    carState = carState,
                    viewModel = viewModel,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }

            GameScreenMode.MULTIPLAYER -> {
                MultiplayerLobbyPanel(
                    profile = profile,
                    onToggleTraffic = viewModel::toggleAiTraffic,
                    onStartWorld = { viewModel.navigateTo(GameScreenMode.DRIVING) },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            GameScreenMode.SETTINGS -> {
                SettingsPanel(
                    profile = profile,
                    onUpdateName = viewModel::updatePlayerName,
                    onToggleAutoCenter = viewModel::toggleAutoCenterChaseCam,
                    onToggleTraffic = viewModel::toggleAiTraffic,
                    onResetCar = viewModel::resetShowroom,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            GameScreenMode.DRIVING -> Unit
        }
    }
}

@Composable
fun PlayerProfilePill(
    playerName: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomObsidian.copy(alpha = 0.72f),
        modifier = Modifier
            .border(1.5.dp, MenuTuningCyan, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("profile_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = playerName,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = ChromeSilver,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = playerName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = ChromeSilver,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BalancePill(balanceSom: Long) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomObsidian.copy(alpha = 0.72f),
        modifier = Modifier
            .border(1.5.dp, MenuPlayYellow, RoundedCornerShape(18.dp))
            .testTag("balance_pill")
    ) {
        Text(
            text = "Balans: $balanceSom so'm",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = ChromeSilver,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun MenuActionTile(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ShowroomObsidian.copy(alpha = 0.58f),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                accentColor.copy(alpha = 0.7f),
                                accentColor,
                                accentColor.copy(alpha = 0.7f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun SubModeBackHeader(
    mode: GameScreenMode,
    selectedCarId: CarId,
    onBack: () -> Unit,
    onToggleAutoOrbit: () -> Unit,
    autoOrbit: Boolean,
    onOpenInspector: () -> Unit
) {
    val activeCar = carById(selectedCarId)
    val title = when (mode) {
        GameScreenMode.AVTOSALON -> "Avtosalon — ${activeCar.displayName}"
        GameScreenMode.TUNING -> "Tuning — ${activeCar.shortName}"
        GameScreenMode.MULTIPLAYER -> "Shahar Rejimi & Trafik"
        GameScreenMode.SETTINGS -> "Sozlamalar"
        else -> ""
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = ShowroomSurface.copy(alpha = 0.88f),
            modifier = Modifier.border(1.dp, SubtleBorder, CircleShape)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("submode_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Orqaga",
                    tint = ChromeSilver
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ShowroomSurface.copy(alpha = 0.85f),
            modifier = Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = ChromeSilver,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        Surface(
            shape = CircleShape,
            color = if (autoOrbit) ElectricCyan.copy(alpha = 0.22f) else ShowroomSurface.copy(alpha = 0.85f),
            modifier = Modifier.border(1.dp, if (autoOrbit) ElectricCyan else SubtleBorder, CircleShape)
        ) {
            IconButton(onClick = onToggleAutoOrbit) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = "Aylantirish",
                    tint = if (autoOrbit) ElectricCyan else ChromeSilver
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = ShowroomSurface.copy(alpha = 0.85f),
            modifier = Modifier.border(1.dp, SubtleBorder, CircleShape)
        ) {
            IconButton(onClick = onOpenInspector) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "glTF Info",
                    tint = ChromeSilver
                )
            }
        }
    }
}

@Composable
private fun AvtosalonSidePanel(
    carState: GentraCarState,
    viewModel: GentraViewModel,
    onStartDriving: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCar = carById(carState.selectedCarId)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomSurface.copy(alpha = 0.90f),
        modifier = modifier
            .widthIn(max = 390.dp)
            .border(1.dp, MenuDealershipGreen.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Avtomobil Tanlash",
                style = MaterialTheme.typography.titleMedium,
                color = MenuDealershipGreen
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CarCatalog.forEach { car ->
                    val selected = car.id == carState.selectedCarId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MenuDealershipGreen.copy(alpha = 0.18f) else ShowroomSurfaceElevated,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MenuDealershipGreen else SubtleBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.selectCar(car.id) }
                            .testTag("select_car_${car.id.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = car.shortName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) MenuDealershipGreen else ChromeSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (car.id == CarId.MALIBU) "2.0T • 250 HP" else "1.5 • 107 HP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlate,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Text(
                text = activeCar.engineSpec,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )

            if (activeCar.supportsDoors) {
                Text(
                    text = "Eshiklar va Qismlar",
                    style = MaterialTheme.typography.labelLarge,
                    color = ChromeSilver
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactToggleChip("Chap old", carState.doorFrontLeftOpen, ElectricCyan, viewModel::toggleFrontLeftDoor, Modifier.weight(1f))
                    CompactToggleChip("O'ng old", carState.doorFrontRightOpen, ElectricCyan, viewModel::toggleFrontRightDoor, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactToggleChip("Chap orqa", carState.doorRearLeftOpen, ElectricCyan, viewModel::toggleRearLeftDoor, Modifier.weight(1f))
                    CompactToggleChip("O'ng orqa", carState.doorRearRightOpen, ElectricCyan, viewModel::toggleRearRightDoor, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactToggleChip("Kapot", carState.hoodOpen, SignalAmber, viewModel::toggleHood, Modifier.weight(1f))
                    CompactToggleChip("Bagaj", carState.trunkOpen, SignalAmber, viewModel::toggleTrunk, Modifier.weight(1f))
                    CompactToggleChip(
                        if (carState.anyDoorOrPanelOpen) "Yopish" else "Hammasi",
                        carState.anyDoorOrPanelOpen,
                        MenuDealershipGreen,
                        { viewModel.setAllPanelsOpen(!carState.anyDoorOrPanelOpen) },
                        Modifier.weight(1f)
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactToggleChip("Faralar", carState.headlightsOn, MenuTuningCyan, viewModel::toggleHeadlights, Modifier.weight(1f))
                    CompactToggleChip("Avariyka", carState.hazardsOn, SignalAmber, viewModel::toggleHazards, Modifier.weight(1f))
                    CompactToggleChip("Salon", carState.cabinDomeOn, ElectricCyan, viewModel::toggleCabinDome, Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    CameraPreset.HERO to "3/4",
                    CameraPreset.FRONT to "Oldi",
                    CameraPreset.SIDE to "Yoni",
                    CameraPreset.REAR to "Orqasi",
                    CameraPreset.TOP to "Tepadan"
                ).forEach { (preset, label) ->
                    CompactToggleChip(
                        label = label,
                        active = !carState.autoOrbit && carState.activeCameraPreset == preset,
                        accent = ElectricCyan,
                        onClick = { viewModel.selectCameraPreset(preset) }
                    )
                }
            }
            Button(
                onClick = onStartDriving,
                colors = ButtonDefaults.buttonColors(containerColor = MenuPlayYellow, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("${activeCar.shortName}ni Haydash (O'ynash)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TuningSidePanel(
    carState: GentraCarState,
    viewModel: GentraViewModel,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomSurface.copy(alpha = 0.90f),
        modifier = modifier
            .widthIn(max = 380.dp)
            .border(1.dp, MenuTuningCyan.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CarCatalog.forEach { car ->
                    CompactToggleChip(
                        label = car.shortName,
                        active = carState.selectedCarId == car.id,
                        accent = MenuTuningCyan,
                        onClick = { viewModel.selectCar(car.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = "Kuzov Rangi: ${carState.selectedPaint.name}",
                style = MaterialTheme.typography.titleMedium,
                color = MenuTuningCyan
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GentraPaintCatalog.forEach { paint ->
                    val selected = paint.id == carState.selectedPaint.id
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(if (selected) 2.5.dp else 1.dp, if (selected) MenuTuningCyan else SubtleBorder, CircleShape)
                            .clickable { viewModel.selectPaint(paint) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(paint.color)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WindowTintLevel.entries.forEach { tint ->
                    CompactToggleChip(
                        label = tint.label,
                        active = carState.tintLevel == tint,
                        accent = MenuTuningCyan,
                        onClick = { viewModel.selectTint(tint) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactToggleChip("Faralar", carState.headlightsOn, MenuTuningCyan, viewModel::toggleHeadlights, Modifier.weight(1f))
                CompactToggleChip("Avariyka", carState.hazardsOn, SignalAmber, viewModel::toggleHazards, Modifier.weight(1f))
                CompactToggleChip("Sport Pasadka", carState.sportStance, BrakeRuby, viewModel::toggleSportStance, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MultiplayerLobbyPanel(
    profile: GameProfileState,
    onToggleTraffic: () -> Unit,
    onStartWorld: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomSurface.copy(alpha = 0.92f),
        modifier = modifier
            .widthIn(max = 360.dp)
            .border(1.dp, MenuMultiplayerBlue.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Keng Shahar & Trafik",
                style = MaterialTheme.typography.titleMedium,
                color = MenuMultiplayerBlue
            )
            Text(
                text = "3D shaharda erkin haydang, oltin halqalardan o'tib +5000 so'm ishlang va boshqa mashinalar bilan harakatlaning.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Shahar trafiki (AI mashinalar)", style = MaterialTheme.typography.bodyMedium, color = ChromeSilver)
                Switch(checked = profile.aiTrafficEnabled, onCheckedChange = { onToggleTraffic() })
            }
            Button(
                onClick = onStartWorld,
                colors = ButtonDefaults.buttonColors(containerColor = MenuMultiplayerBlue, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Shaharga Kirish", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    profile: GameProfileState,
    onUpdateName: (String) -> Unit,
    onToggleAutoCenter: () -> Unit,
    onToggleTraffic: () -> Unit,
    onResetCar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nameInput by remember(profile.playerName) { mutableStateOf(profile.playerName) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ShowroomSurface.copy(alpha = 0.92f),
        modifier = modifier
            .widthIn(max = 360.dp)
            .border(1.dp, MenuSettingsMagenta.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "O'yin Sozlamalari",
                style = MaterialTheme.typography.titleMedium,
                color = MenuSettingsMagenta
            )
            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    onUpdateName(it)
                },
                label = { Text("Haydovchi ismi") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kamerani avtomatik tekislash", style = MaterialTheme.typography.bodyMedium, color = ChromeSilver)
                Switch(checked = profile.autoCenterChaseCam, onCheckedChange = { onToggleAutoCenter() })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Yo'llarda trafik mashinalari", style = MaterialTheme.typography.bodyMedium, color = ChromeSilver)
                Switch(checked = profile.aiTrafficEnabled, onCheckedChange = { onToggleTraffic() })
            }
            Button(
                onClick = onResetCar,
                colors = ButtonDefaults.buttonColors(containerColor = ShowroomSurfaceElevated, contentColor = ChromeSilver),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mashinani asl holiga qaytarish")
            }
        }
    }
}

@Composable
private fun CompactToggleChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) accent.copy(alpha = 0.22f) else ShowroomSurfaceElevated,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, if (active) accent else SubtleBorder, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accent else ChromeSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
