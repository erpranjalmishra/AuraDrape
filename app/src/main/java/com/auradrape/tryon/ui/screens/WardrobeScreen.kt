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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.auradrape.tryon.ui.AuraDrapeUiState
import com.auradrape.tryon.ui.components.EditorialBlushCard
import com.auradrape.tryon.ui.components.EditorialCard
import com.auradrape.tryon.ui.theme.LocalEditorialTokens
import java.io.File

@Composable
fun WardrobeScreen(
    state: AuraDrapeUiState,
    onSelectGarment: (String) -> Unit,
    onShareLookPath: (String, String) -> Unit,
    onDeleteLook: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEditorialTokens.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EditorialBlushCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Your AuraDrape Wardrobe",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${state.savedLooks.size} saved try-on looks • ${state.garments.size} dresses synced across Studio & 3D Runway.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        if (state.savedLooks.isEmpty()) {
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Checkroom,
                            contentDescription = null,
                            tint = tokens.berryStart,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Saved Looks Yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Tap Save in Photo Studio after trying on a dress to build your personal lookbook.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        } else {
            items(state.savedLooks, key = { it.id }) { look ->
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = File(look.resultPath),
                            contentDescription = look.garmentName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(90.dp, 122.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.subtleSurface)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = look.garmentName,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${look.engineUsed.label} • ${look.sourceApp}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.berryStart,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = look.stylistSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onShareLookPath(look.resultPath, look.garmentName) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(tokens.subtleSurface)
                            ) {
                                Icon(Icons.Rounded.Share, "Share Look", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onDeleteLook(look.id) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(tokens.subtleSurface)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete Look", tint = tokens.berryStart, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Captured & Starter Garments",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(state.garments, key = { it.id }) { g ->
            val active = g.id == state.selectedGarmentId
            EditorialCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectGarment(g.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = File(g.cutOutPath),
                        contentDescription = g.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(58.dp, 74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.subtleSurface)
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp))
                            .padding(4.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = g.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${g.category.label} • ${g.sourceApp}",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ColorSwatchDot(g.primaryColorHex)
                            ColorSwatchDot(g.secondaryColorHex)
                            Text(
                                text = g.primaryColorHex,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    if (active) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.berryBrush)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("Active", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchDot(hex: String) {
    val color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFFD8005E))
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
    )
}
