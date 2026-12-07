package com.auradrape.tryon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auradrape.tryon.domain.ShoppingAppTarget
import com.auradrape.tryon.ui.AuraDrapeViewModel
import com.auradrape.tryon.ui.components.AuraDrapeTopHeader
import com.auradrape.tryon.ui.components.AuraGlassFloatingNavBar
import com.auradrape.tryon.ui.components.AuraNavItem
import com.auradrape.tryon.ui.screens.Avatar3DScreen
import com.auradrape.tryon.ui.screens.OverlayHubScreen
import com.auradrape.tryon.ui.screens.StudioTryOnScreen
import com.auradrape.tryon.ui.screens.WardrobeScreen
import com.auradrape.tryon.ui.sheets.AiSettingsDialog
import com.auradrape.tryon.ui.theme.AuraDrapeTheme
import com.auradrape.tryon.ui.theme.LocalEditorialTokens
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: AuraDrapeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIncomingShareIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            AuraDrapeTheme(darkTheme = state.isDark) {
                AuraDrapeAppRoot(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION")
            val uri: Uri? = intent.getParcelableExtra(Intent.EXTRA_STREAM)
            if (uri != null) {
                decodeUriBitmap(uri)?.let { bmp ->
                    viewModel.importDressBitmap(bmp, "Shared Shopping App")
                }
            }
        }
    }

    internal fun decodeUriBitmap(uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(contentResolver, uri)
        }
    }.getOrNull()
}

@Composable
private fun AuraDrapeAppRoot(
    state: com.auradrape.tryon.ui.AuraDrapeUiState,
    viewModel: AuraDrapeViewModel
) {
    val context = LocalContext.current
    val activity = context as MainActivity
    val tokens = LocalEditorialTokens.current
    val hazeState = remember { HazeState() }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        viewModel.onProjectionPermissionGranted(res.resultCode, res.data)
    }

    val dressGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            activity.decodeUriBitmap(uri)?.let { bmp ->
                viewModel.importDressBitmap(bmp, "Gallery Dress")
            }
        }
    }

    val userPhotoGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            activity.decodeUriBitmap(uri)?.let { bmp ->
                viewModel.importUserPhoto(bmp, "My Photo")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            activity.decodeUriBitmap(uri)?.let { bmp ->
                viewModel.importDressBitmap(bmp, "Camera Snap")
            }
        }
    }

    fun launchCameraDressSnap() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val photoFile = File(dir, "dress_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlayPermissionLauncher.launch(intent)
    }

    fun requestScreenSnapPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val mgr = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    fun launchShoppingApp(target: ShoppingAppTarget) {
        if (state.canDrawOverlays && !state.isOverlayRunning) {
            viewModel.startOverlayService(context)
        }
        val pm = context.packageManager
        val launchIntent = target.packageNames.firstNotNullOfOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        } ?: Intent(Intent.ACTION_VIEW, Uri.parse(target.fallbackUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(launchIntent) }
    }

    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(3200L)
            viewModel.clearStatusMessage()
        }
    }

    val navItems = remember {
        listOf(
            AuraNavItem("overlay", "Overlay", Icons.Rounded.Layers),
            AuraNavItem("studio", "Studio", Icons.Rounded.PhotoFilter),
            AuraNavItem("studio3d", "3D Model", Icons.Rounded.ViewInAr),
            AuraNavItem("wardrobe", "Wardrobe", Icons.Rounded.Checkroom)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .statusBarsPadding()
        ) {
            AuraDrapeTopHeader(
                title = "AuraDrape",
                badgeIcon = Icons.Rounded.AutoAwesome,
                statusLabel = when {
                    state.isOverlayRunning -> "Overlay On"
                    state.aiMode == com.auradrape.tryon.domain.AppAiMode.ONLINE_GEMINI -> "Online AI"
                    else -> "ML Kit Offline"
                },
                statusActive = state.isOverlayRunning || state.aiMode == com.auradrape.tryon.domain.AppAiMode.OFFLINE_ML_KIT,
                isDark = state.isDark,
                onOpenAiSettings = { viewModel.openAiSettings(true) },
                onToggleTheme = { viewModel.toggleTheme() }
            )

            Box(modifier = Modifier.weight(1f)) {
                when (state.selectedTab) {
                    "studio" -> StudioTryOnScreen(
                        state = state,
                        onSelectModel = { viewModel.selectModel(it) },
                        onSelectGarment = { viewModel.selectGarment(it) },
                        onPickUserPhoto = {
                            userPhotoGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickDressPhoto = {
                            dressGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRunActiveTryOn = { viewModel.runActiveTryOn() },
                        onRecalibrateMlKit = { viewModel.recalibrateAndRenderOfflineMlKit() },
                        onSelectAiMode = { viewModel.setAiMode(it) },
                        onRequestStylistNotes = { viewModel.requestGeminiStyleNotes() },
                        onToggleFitGuides = { viewModel.toggleFitGuides() },
                        onToggleBeforeAfter = { viewModel.toggleBeforeAfter() },
                        onCompareSplitChange = { viewModel.setCompareSplit(it) },
                        onUpdateAnchors = { viewModel.updateActiveAnchors(it) },
                        onSaveLook = { viewModel.saveCurrentLookToWardrobe() },
                        onShareRender = { viewModel.shareCurrentRender(context) }
                    )

                    "studio3d" -> Avatar3DScreen(
                        state = state,
                        onSelectGarment = { viewModel.selectGarment(it) },
                        onApplyPreset = { viewModel.applyBodyPreset(it) },
                        onSetPose = { viewModel.setPose(it) },
                        onSetSkinTone = { viewModel.setSkinTone(it) },
                        onUpdateMeasurements = { viewModel.updateMeasurements(it) },
                        onToggleAutoSpin = { viewModel.toggleAutoSpin3D() },
                        onZoomChange = { viewModel.setZoom3D(it) }
                    )

                    "wardrobe" -> WardrobeScreen(
                        state = state,
                        onSelectGarment = {
                            viewModel.selectGarment(it)
                            viewModel.selectTab("studio")
                        },
                        onShareLookPath = { path, title ->
                            android.graphics.BitmapFactory.decodeFile(path)?.let { bmp ->
                                viewModel.shareBitmap(context, bmp, title)
                            }
                        },
                        onDeleteLook = { viewModel.deleteLook(it) }
                    )

                    else -> OverlayHubScreen(
                        state = state,
                        shoppingTargets = viewModel.shoppingTargets,
                        onRequestOverlayPermission = { requestOverlayPermission() },
                        onRequestScreenSnapPermission = { requestScreenSnapPermission() },
                        onToggleOverlayService = {
                            if (state.isOverlayRunning) {
                                viewModel.stopOverlayService(context)
                            } else {
                                viewModel.startOverlayService(context)
                            }
                        },
                        onLaunchShoppingApp = { launchShoppingApp(it) },
                        onPickDressFromGallery = {
                            dressGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onSnapDressWithCamera = { launchCameraDressSnap() },
                        onPickUserPhoto = {
                            userPhotoGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenStudio = { viewModel.selectTab("studio") },
                        onOpen3D = { viewModel.selectTab("studio3d") },
                        onSelectAiMode = { viewModel.setAiMode(it) }
                    )
                }
            }
        }

        // Transient editorial status pill
        state.statusMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xEE0D0D12))
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
        }

        // Exact AuraDial / Kairo Frosted-Glass Floating Bottom Navigation Capsule
        AuraGlassFloatingNavBar(
            items = navItems,
            selectedId = state.selectedTab,
            onSelect = { viewModel.selectTab(it) },
            chromeHazeState = hazeState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .fillMaxWidth()
        )
    }

    if (state.showAiSettings) {
        AiSettingsDialog(
            currentMode = state.aiMode,
            currentKey = state.geminiApiKey,
            currentImageModel = state.geminiImageModel,
            isTesting = state.isTestingAi,
            testResult = state.aiTestResult,
            onSelectMode = { viewModel.setAiMode(it) },
            onTestKey = { viewModel.testGeminiConnection(it) },
            onSave = { key, model -> viewModel.saveAiSettings(key, model) },
            onDismiss = { viewModel.openAiSettings(false) }
        )
    }
}
