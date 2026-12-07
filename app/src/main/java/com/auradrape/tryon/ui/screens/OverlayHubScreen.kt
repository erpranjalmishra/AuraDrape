package com.auradrape.tryon.ui.screens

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
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.domain.ShoppingAppTarget
import com.auradrape.tryon.ui.AuraDrapeUiState
import com.auradrape.tryon.ui.components.AuraPillChip
import com.auradrape.tryon.ui.components.BerryCtaButton
import com.auradrape.tryon.ui.components.EditorialBlushCard
import com.auradrape.tryon.ui.components.EditorialCard
import com.auradrape.tryon.ui.components.EditorialDarkBanner
import com.auradrape.tryon.ui.theme.LocalEditorialTokens

@Composable
fun OverlayHubScreen(
    state: AuraDrapeUiState,
    shoppingTargets: List<ShoppingAppTarget>,
    onRequestOverlayPermission: () -> Unit,
    onRequestScreenSnapPermission: () -> Unit,
    onToggleOverlayService: () -> Unit,
    onLaunchShoppingApp: (ShoppingAppTarget) -> Unit,
    onPickDressFromGallery: () -> Unit,
    onSnapDressWithCamera: () -> Unit,
    onPickUserPhoto: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpen3D: () -> Unit,
    onSelectAiMode: (AppAiMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Explicit Offline vs Online AI Engine Mode Switcher
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AI Engine Mode",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = tokens.berryStart,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AuraPillChip(
                            label = "Offline ML Kit",
                            selected = state.aiMode == AppAiMode.OFFLINE_ML_KIT,
                            onClick = { onSelectAiMode(AppAiMode.OFFLINE_ML_KIT) },
                            icon = Icons.Rounded.OfflineBolt,
                            modifier = Modifier.weight(1f)
                        )
                        AuraPillChip(
                            label = "Online Cloud AI",
                            selected = state.aiMode == AppAiMode.ONLINE_GEMINI,
                            onClick = { onSelectAiMode(AppAiMode.ONLINE_GEMINI) },
                            icon = Icons.Rounded.CloudDone,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.aiMode.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "On-Device Google ML Kit Active: Subject Segmentation • 33-Joint Pose • Selfie Silhouette Mask • Image Labeling • Face & Skin-Tone Sync",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.safeGreen
                    )
                }
            }
        }

        item {
            EditorialBlushCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shop & Try-On Everywhere",
                                style = MaterialTheme.typography.headlineSmall,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Float the AuraDrape Glass Orb over Myntra, Amazon, Zara or Flipkart. Snap any dress right on screen and fit it onto your photo or 3D avatar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Two-step permission status cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PermissionPillBox(
                            stepLabel = "1. Float Over Apps",
                            granted = state.canDrawOverlays,
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier.weight(1f)
                        )
                        PermissionPillBox(
                            stepLabel = "2. Snap Screen",
                            granted = state.hasProjectionToken,
                            onClick = onRequestScreenSnapPermission,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BerryCtaButton(
                            label = if (state.isOverlayRunning) "Stop Floating Orb" else "Launch Shopping Overlay",
                            icon = if (state.isOverlayRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            onClick = {
                                if (!state.canDrawOverlays) {
                                    onRequestOverlayPermission()
                                } else if (!state.hasProjectionToken && !state.isOverlayRunning) {
                                    onRequestScreenSnapPermission()
                                } else {
                                    onToggleOverlayService()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.overlayStatus,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        // Launch Shopping App Section
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Jump to Shopping Apps",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            tint = tokens.berryStart,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Opens your installed app (or web store) with the floating orb ready.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(shoppingTargets) { app ->
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(tokens.subtleSurface)
                                    .border(1.dp, tokens.cardBorder, RoundedCornerShape(18.dp))
                                    .clickable { onLaunchShoppingApp(app) }
                                    .padding(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = app.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = tokens.berryStart,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = app.tagline,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Local Dress & Photo Input
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Direct Capture & Model Setup",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickCaptureTile(
                            title = "Dress Photo",
                            subtitle = "Gallery / Share",
                            icon = Icons.Rounded.PhotoLibrary,
                            onClick = onPickDressFromGallery,
                            modifier = Modifier.weight(1f)
                        )
                        QuickCaptureTile(
                            title = "Camera Snap",
                            subtitle = "Store / Rack",
                            icon = Icons.Rounded.CameraAlt,
                            onClick = onSnapDressWithCamera,
                            modifier = Modifier.weight(1f)
                        )
                        QuickCaptureTile(
                            title = "Your Photo",
                            subtitle = "Upload Model",
                            icon = Icons.Rounded.PersonAddAlt1,
                            onClick = onPickUserPhoto,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Live Studio & 3D Preview Card
        item {
            EditorialDarkBanner(
                title = "Open Live Fitting & 3D Runway",
                subtitle = state.selectedGarment?.let {
                    "Currently fitted: ${it.name} (${it.category.label})"
                } ?: "Spin your customized 3D model or fit directly on your photo",
                icon = Icons.Rounded.Layers,
                onClick = onOpen3D
            )
        }

        if (state.renderedTryOnBitmap != null) {
            item {
                EditorialCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenStudio
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            bitmap = state.renderedTryOnBitmap.asImageBitmap(),
                            contentDescription = "Latest Fit Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(82.dp, 108.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.subtleSurface)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Latest Fit Preview",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${state.selectedGarment?.name ?: "Garment"} on ${state.selectedModel?.label ?: "Model"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary,
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tap to inspect Before/After & Gemini Gen-AI ->",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.berryStart,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPillBox(
    stepLabel: String,
    granted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.cardSurface.copy(alpha = 0.85f))
            .border(
                1.dp,
                if (granted) tokens.safeGreen else tokens.cardBorder,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.AddAPhoto,
            contentDescription = null,
            tint = if (granted) tokens.safeGreen else tokens.berryStart,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stepLabel,
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (granted) "Ready" else "Tap to allow",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) tokens.safeGreen else tokens.textSecondary
            )
        }
    }
}

@Composable
private fun QuickCaptureTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.subtleSurface)
            .border(1.dp, tokens.cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tokens.berryBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textPrimary,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium.copy(color = tokens.textSecondary),
            maxLines = 1
        )
    }
}
