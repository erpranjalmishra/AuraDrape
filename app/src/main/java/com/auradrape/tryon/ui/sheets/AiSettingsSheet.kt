package com.auradrape.tryon.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.ui.components.AuraPillChip
import com.auradrape.tryon.ui.components.BerryCtaButton
import com.auradrape.tryon.ui.theme.LocalEditorialTokens

@Composable
fun AiSettingsDialog(
    currentMode: AppAiMode,
    currentKey: String,
    currentImageModel: String,
    isTesting: Boolean,
    testResult: String?,
    onSelectMode: (AppAiMode) -> Unit,
    onTestKey: (String) -> Unit,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalEditorialTokens.current
    var apiKey by remember(currentKey) { mutableStateOf(currentKey) }
    var selectedModel by remember(currentImageModel) { mutableStateOf(currentImageModel) }

    val models = listOf(
        "gemini-nano-banana-2.1" to "Nano Banana 2.1",
        "gemini-3-pro-image" to "Nano Banana Pro",
        "gemini-3.1-flash-lite-image" to "Flash Lite Image"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = tokens.cardSurface,
        title = {
            Text(
                text = "Offline ML Kit & Cloud AI",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuraPillChip(
                        label = "Offline ML Kit",
                        selected = currentMode == AppAiMode.OFFLINE_ML_KIT,
                        onClick = { onSelectMode(AppAiMode.OFFLINE_ML_KIT) },
                        modifier = Modifier.weight(1f)
                    )
                    AuraPillChip(
                        label = "Online Cloud AI",
                        selected = currentMode == AppAiMode.ONLINE_GEMINI,
                        onClick = { onSelectMode(AppAiMode.ONLINE_GEMINI) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Offline Mode runs Google ML Kit (Subject Segmentation, 33-Keypoint Pose, Selfie Silhouette, Image Labeling, Face Skin Tone) + OpenGL 3D Model locally. Online Mode adds Gemini Nano Banana 2.1 synthesis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key (AIza...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Cloud Try-On Model",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEach { (id, label) ->
                        AuraPillChip(
                            label = "$label ($id)",
                            selected = selectedModel == id,
                            onClick = { selectedModel = id },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { onTestKey(apiKey) },
                        enabled = !isTesting
                    ) {
                        Text(if (isTesting) "Testing..." else "Test w/ Gemini 4")
                    }
                }
                if (!testResult.isNullOrBlank()) {
                    Text(
                        text = testResult,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (testResult.startsWith("Connected")) tokens.safeGreen else tokens.berryStart
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            BerryCtaButton(
                label = "Save Settings",
                icon = Icons.Rounded.Check,
                onClick = { onSave(apiKey, selectedModel) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textSecondary)
            }
        }
    )
}
