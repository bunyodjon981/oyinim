package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.GltfSceneSummary
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ShowroomObsidian
import com.example.ui.theme.ShowroomSurface
import com.example.ui.theme.ShowroomSurfaceElevated
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SubtleBorder
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GltfInspectorSheet(
    summary: GltfSceneSummary?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ShowroomSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = summary?.carName ?: "glTF 2.0 Scene & Attribution",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("inspector_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close inspector"
                    )
                }
            }

            if (summary == null) {
                Text(
                    text = "Loading scene.gltf metadata...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )
            } else {
                // Status card for scene.gltf / scene.bin
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ShowroomSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = if (summary.binaryPresentInAssets) ElectricCyan else SignalAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (summary.binaryPresentInAssets) {
                                    "Real glTF 2.0 Model Loaded (${summary.bufferUri})"
                                } else {
                                    "Procedural 3D CAD Active (${summary.bufferUri} absent)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (summary.binaryPresentInAssets) ElectricCyan else SignalAmber
                            )
                        }
                        Text(
                            text = if (summary.binaryPresentInAssets) {
                                "Rendering real glTF ${summary.gltfVersion} geometry (${summary.meshCount} meshes, ${summary.nodeCount} nodes) directly from bundled ${summary.bufferUri}."
                            } else {
                                "The repository includes scene.gltf (${summary.meshCount} meshes, ${summary.nodeCount} nodes) referencing ${summary.bufferUri} (${summary.bufferByteLength / (1024 * 1024)} MB), which was omitted upstream."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate
                        )
                    }
                }

                // Stats row
                val fmt = NumberFormat.getIntegerInstance(Locale.US)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "VERTICES",
                        value = fmt.format(summary.totalVertices),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "MESHES",
                        value = summary.meshCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "MATERIALS",
                        value = summary.materialCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Named glTF node parts
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SCENE NODES (scene.gltf)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summary.topLevelParts.take(28).forEach { part ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ShowroomObsidian,
                                modifier = Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = part,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Material swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PBR MATERIALS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summary.materials.distinctBy { it.name }.take(18).forEach { mat ->
                            val swatchColor = runCatching {
                                Color(android.graphics.Color.parseColor(mat.baseColorHex))
                            }.getOrDefault(Color.Gray)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ShowroomSurfaceElevated,
                                modifier = Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    )
                                    Text(
                                        text = mat.name,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = SubtleBorder)

                // CC-BY-4.0 License Attribution
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "MODEL ATTRIBUTION (license.txt)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = summary.licenseText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate
                    )
                    Text(
                        text = "3D Character (odam): \"Invisible Woman\" by Crotolamo — CC-BY-4.0 (bunyodjon981/odam).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ShowroomSurfaceElevated,
        modifier = modifier.border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
