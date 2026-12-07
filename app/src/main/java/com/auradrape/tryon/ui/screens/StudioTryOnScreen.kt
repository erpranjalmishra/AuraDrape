package com.auradrape.tryon.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.domain.TorsoFitAnchors
import com.auradrape.tryon.ui.AuraDrapeUiState
import com.auradrape.tryon.ui.components.AuraPillChip
import com.auradrape.tryon.ui.components.BerryCtaButton
import com.auradrape.tryon.ui.components.EditorialCard
import com.auradrape.tryon.ui.theme.LocalEditorialTokens
import java.io.File

@Composable
fun StudioTryOnScreen(
    state: AuraDrapeUiState,
    onSelectModel: (String) -> Unit,
    onSelectGarment: (String) -> Unit,
    onPickUserPhoto: () -> Unit,
    onPickDressPhoto: () -> Unit,
    onRunActiveTryOn: () -> Unit,
    onRecalibrateMlKit: () -> Unit,
    onSelectAiMode: (AppAiMode) -> Unit,
    onRequestStylistNotes: () -> Unit,
    onToggleFitGuides: () -> Unit,
    onToggleBeforeAfter: () -> Unit,
    onCompareSplitChange: (Float) -> Unit,
    onUpdateAnchors: ((TorsoFitAnchors) -> TorsoFitAnchors) -> Unit,
    onSaveLook: () -> Unit,
    onShareRender: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current
    val model = state.selectedModel
    val garment = state.selectedGarment

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Offline Google ML Kit vs Online Cloud Mode Switcher
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AuraPillChip(
                            label = "Offline (ML Kit)",
                            selected = state.aiMode == AppAiMode.OFFLINE_ML_KIT,
                            onClick = { onSelectAiMode(AppAiMode.OFFLINE_ML_KIT) },
                            modifier = Modifier.weight(1f)
                        )
                        AuraPillChip(
                            label = "Online (Gemini AI)",
                            selected = state.aiMode == AppAiMode.ONLINE_GEMINI,
                            onClick = { onSelectAiMode(AppAiMode.ONLINE_GEMINI) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (state.activePoseSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.activePoseSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.safeGreen
                        )
                    }
                }
            }
        }

        // Primary Photo Try-On Stage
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
                                text = garment?.name ?: "Select Dress",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.lastEngineUsed.label} • ${model?.label ?: "Studio Model"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AuraPillChip(
                                label = "Compare",
                                selected = state.showBeforeAfter,
                                onClick = onToggleBeforeAfter,
                                icon = Icons.Rounded.Compare
                            )
                            AuraPillChip(
                                label = "Fit",
                                selected = state.showFitGuides,
                                onClick = onToggleFitGuides,
                                icon = Icons.Rounded.Tune
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.76f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(tokens.subtleSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        val afterBmp = state.renderedTryOnBitmap
                        val beforeBmp = state.activeUserBitmap

                        if (afterBmp != null && beforeBmp != null && state.showBeforeAfter) {
                            val afterImg = afterBmp.asImageBitmap()
                            val beforeImg = beforeBmp.asImageBitmap()
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val splitX = w * state.compareSplit
                                drawImage(
                                    image = beforeImg,
                                    dstSize = IntSize(w.toInt(), h.toInt())
                                )
                                clipRect(left = splitX, top = 0f, right = w, bottom = h) {
                                    drawImage(
                                        image = afterImg,
                                        dstSize = IntSize(w.toInt(), h.toInt())
                                    )
                                }
                                drawLine(
                                    color = Color(0xFFFF2A7A),
                                    start = Offset(splitX, 0f),
                                    end = Offset(splitX, h),
                                    strokeWidth = 5f
                                )
                            }
                        } else if (afterBmp != null) {
                            Image(
                                bitmap = afterBmp.asImageBitmap(),
                                contentDescription = "Virtual Try-On Result",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Torso Anchor Overlay Guides when tuning fit
                        if (state.showFitGuides && model != null) {
                            val a = model.anchors
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val lx = size.width * a.shoulderLeftX
                                val rx = size.width * a.shoulderRightX
                                val sy = size.height * a.shoulderY
                                val wy = size.height * a.waistY
                                val hy = size.height * a.hemY
                                drawLine(Color(0xFFFF2A7A), Offset(lx, sy), Offset(rx, sy), strokeWidth = 5f)
                                drawLine(Color(0xFF34D399), Offset(lx * 1.1f, wy), Offset(rx * 0.94f, wy), strokeWidth = 4f)
                                drawLine(Color(0xFFF2B229), Offset(lx * 0.85f, hy), Offset(rx * 1.06f, hy), strokeWidth = 4f)
                            }
                        }

                        // Floating extracted dress thumbnail pip
                        state.activeCutoutBitmap?.let { cut ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(72.dp, 94.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .padding(4.dp)
                            ) {
                                Image(
                                    bitmap = cut.asImageBitmap(),
                                    contentDescription = "Isolated Dress",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (state.isRendering) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.36f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }

                    if (state.showBeforeAfter) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Slider(
                            value = state.compareSplit,
                            onValueChange = onCompareSplitChange,
                            colors = SliderDefaults.colors(thumbColor = tokens.berryStart, activeTrackColor = tokens.berryStart)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val ctaLabel = when {
                            state.aiMode == AppAiMode.OFFLINE_ML_KIT -> "Fit w/ ML Kit Offline"
                            state.geminiApiKey.isBlank() -> "Setup Gemini Online"
                            else -> "Render Gemini Online"
                        }
                        BerryCtaButton(
                            label = ctaLabel,
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = onRunActiveTryOn,
                            enabled = !state.isRendering,
                            modifier = Modifier.weight(1f)
                        )
                        AuraPillChip(
                            label = "Auto-Pose",
                            selected = false,
                            onClick = onRecalibrateMlKit
                        )
                        AuraPillChip(
                            label = "Save",
                            selected = false,
                            onClick = onSaveLook,
                            icon = Icons.Rounded.BookmarkAdd
                        )
                        AuraPillChip(
                            label = "Share",
                            selected = false,
                            onClick = onShareRender,
                            icon = Icons.Rounded.Share
                        )
                    }
                }
            }
        }

        // Interactive Fit Tuning Card
        if (state.showFitGuides && model != null) {
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Torso Alignment & Drape Mesh",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        AnchorSliderRow("Shoulder Y", model.anchors.shoulderY, 0.12f..0.42f) { v ->
                            onUpdateAnchors { it.copy(shoulderY = v) }
                        }
                        AnchorSliderRow("Waist Y", model.anchors.waistY, 0.32f..0.62f) { v ->
                            onUpdateAnchors { it.copy(waistY = v) }
                        }
                        AnchorSliderRow("Hem Length Y", model.anchors.hemY, 0.56f..0.92f) { v ->
                            onUpdateAnchors { it.copy(hemY = v) }
                        }
                        AnchorSliderRow("Waist Pinch", model.anchors.waistPinch, 0.65f..1.10f) { v ->
                            onUpdateAnchors { it.copy(waistPinch = v) }
                        }
                        AnchorSliderRow("Skirt Flare", model.anchors.hipFlare, 0.95f..1.45f) { v ->
                            onUpdateAnchors { it.copy(hipFlare = v) }
                        }
                    }
                }
            }
        }

        // Stylist Analysis Card
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AI Style & Silhouette Notes",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        AuraPillChip(
                            label = "Ask Gemini 4",
                            selected = false,
                            onClick = onRequestStylistNotes,
                            icon = Icons.Rounded.AutoAwesome
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.stylistInsight.ifBlank { "Pick a garment or snap one from any shopping app." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        // Switch Model / Upload Own Photo Strip
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Your Photo & Models", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        AuraPillChip(
                            label = "Upload Photo",
                            selected = true,
                            onClick = onPickUserPhoto,
                            icon = Icons.Rounded.PersonAddAlt1
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.models) { m ->
                            val selected = m.id == model?.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(86.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) tokens.blushBrush else tokens.berryBrush.let { tokens.subtleSurface.let { s -> androidx.compose.ui.graphics.SolidColor(s) } })
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) tokens.berryStart else tokens.cardBorder,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onSelectModel(m.id) }
                                    .padding(6.dp)
                            ) {
                                AsyncImage(
                                    model = File(m.photoPath),
                                    contentDescription = m.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp, 84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = m.label,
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

        // Captured & Designer Dress Strip
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dress Rack (${state.garments.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        AuraPillChip(
                            label = "Add Dress",
                            selected = false,
                            onClick = onPickDressPhoto,
                            icon = Icons.Rounded.PhotoLibrary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.garments) { g ->
                            val selected = g.id == garment?.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(96.dp)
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
                                    modifier = Modifier
                                        .size(76.dp, 92.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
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
    }
}

@Composable
private fun AnchorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val tokens = LocalEditorialTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textSecondary,
            modifier = Modifier.width(102.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = tokens.berryStart, activeTrackColor = tokens.berryStart),
            modifier = Modifier.weight(1f)
        )
    }
}
