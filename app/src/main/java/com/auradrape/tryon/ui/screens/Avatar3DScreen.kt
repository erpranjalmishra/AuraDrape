package com.auradrape.tryon.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.AvatarPose
import com.auradrape.tryon.domain.BodyBuildPreset
import com.auradrape.tryon.domain.GarmentCategory
import com.auradrape.tryon.domain.SkinTonePreset
import com.auradrape.tryon.ui.AuraDrapeUiState
import com.auradrape.tryon.ui.components.AuraPillChip
import com.auradrape.tryon.ui.components.EditorialCard
import com.auradrape.tryon.ui.theme.LocalEditorialTokens
import com.auradrape.tryon.ui.threed.Avatar3DCanvas
import java.io.File

@Composable
fun Avatar3DScreen(
    state: AuraDrapeUiState,
    onSelectGarment: (String) -> Unit,
    onApplyPreset: (BodyBuildPreset) -> Unit,
    onSetPose: (AvatarPose) -> Unit,
    onSetSkinTone: (SkinTonePreset) -> Unit,
    onUpdateMeasurements: ((AvatarMeasurements) -> AvatarMeasurements) -> Unit,
    onToggleAutoSpin: () -> Unit,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current
    val garment = state.selectedGarment
    val meas = state.measurements

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Real-Time OpenGL ES 3D Runway Stage
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Interactive 3D Dress Model",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Drag to spin 360° • Wearing ${garment?.name ?: "Starter Dress"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AuraPillChip(
                            label = if (state.autoSpin3D) "Turntable" else "Paused",
                            selected = state.autoSpin3D,
                            onClick = onToggleAutoSpin,
                            icon = if (state.autoSpin3D) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(20.dp))
                    ) {
                        Avatar3DCanvas(
                            measurements = meas,
                            garmentCategory = garment?.category ?: GarmentCategory.FULL_DRESS,
                            waistTaper = garment?.waistTaper ?: 0.80f,
                            hemFlare = garment?.hemFlare ?: 1.24f,
                            garmentBitmap = state.activeCutoutBitmap,
                            autoSpin = state.autoSpin3D,
                            zoomDistance = state.zoom3D,
                            isDark = state.isDark
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Autorenew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${meas.heightCm.toInt()} cm • ${meas.pose.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Camera Zoom",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                            modifier = Modifier.width(96.dp)
                        )
                        Slider(
                            value = state.zoom3D,
                            onValueChange = onZoomChange,
                            valueRange = 2.0f..4.4f,
                            colors = SliderDefaults.colors(thumbColor = tokens.berryStart, activeTrackColor = tokens.berryStart),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Quick Garment Swap Strip for 3D Mannequin
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Try Snapped Dresses on 3D Model",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.garments) { g ->
                            val selected = g.id == garment?.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(88.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(tokens.subtleSurface)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) tokens.berryStart else tokens.cardBorder,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onSelectGarment(g.id) }
                                    .padding(6.dp)
                            ) {
                                AsyncImage(
                                    model = File(g.cutOutPath),
                                    contentDescription = g.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(66.dp, 82.dp)
                                )
                                Text(
                                    text = g.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Body Proportions, Skin Tone, Pose & Size Presets
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Custom Body Proportions", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BodyBuildPreset.entries) { preset ->
                            AuraPillChip(
                                label = preset.label,
                                selected = kotlin.math.abs(meas.waistScale - preset.waistRatio) < 0.03f,
                                onClick = { onApplyPreset(preset) }
                            )
                        }
                    }

                    Text("Stance Pose", style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AvatarPose.entries) { pose ->
                            AuraPillChip(
                                label = pose.label,
                                selected = meas.pose == pose,
                                onClick = { onSetPose(pose) }
                            )
                        }
                    }

                    Text("Skin Tone", style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkinTonePreset.entries.forEach { tone ->
                            val selected = meas.skinTone == tone
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(tone.argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) tokens.berryStart else tokens.cardBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { onSetSkinTone(tone) }
                            )
                        }
                    }

                    MorphSlider("Height", "${meas.heightCm.toInt()} cm", meas.heightCm, 150f..190f) { v ->
                        onUpdateMeasurements { it.copy(heightCm = v) }
                    }
                    MorphSlider("Shoulders", "${(meas.shoulderScale * 100).toInt()}%", meas.shoulderScale, 0.80f..1.25f) { v ->
                        onUpdateMeasurements { it.copy(shoulderScale = v) }
                    }
                    MorphSlider("Chest / Bust", "${(meas.bustScale * 100).toInt()}%", meas.bustScale, 0.80f..1.28f) { v ->
                        onUpdateMeasurements { it.copy(bustScale = v) }
                    }
                    MorphSlider("Waist", "${(meas.waistScale * 100).toInt()}%", meas.waistScale, 0.72f..1.22f) { v ->
                        onUpdateMeasurements { it.copy(waistScale = v) }
                    }
                    MorphSlider("Hips", "${(meas.hipScale * 100).toInt()}%", meas.hipScale, 0.82f..1.30f) { v ->
                        onUpdateMeasurements { it.copy(hipScale = v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MorphSlider(
    label: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val tokens = LocalEditorialTokens.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Text(
                text = readout,
                style = MaterialTheme.typography.labelLarge,
                color = tokens.berryStart,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = tokens.berryStart, activeTrackColor = tokens.berryStart)
        )
    }
}
