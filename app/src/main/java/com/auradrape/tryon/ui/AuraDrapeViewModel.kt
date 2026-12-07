package com.auradrape.tryon.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.auradrape.tryon.ai.GeminiTryOnClient
import com.auradrape.tryon.data.WardrobeStore
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.AvatarPose
import com.auradrape.tryon.domain.BodyBuildPreset
import com.auradrape.tryon.domain.ClothWarpEngine
import com.auradrape.tryon.domain.GarmentItem
import com.auradrape.tryon.domain.SavedLook
import com.auradrape.tryon.domain.ShoppingAppTarget
import com.auradrape.tryon.domain.SkinTonePreset
import com.auradrape.tryon.domain.TorsoFitAnchors
import com.auradrape.tryon.domain.TryOnRenderEngine
import com.auradrape.tryon.domain.UserModelProfile
import com.auradrape.tryon.ml.MlKitOnDeviceEngine
import com.auradrape.tryon.service.ScreenSnapBus
import com.auradrape.tryon.service.ShoppingOverlayService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class AuraDrapeUiState(
    val isDark: Boolean = false,
    val aiMode: AppAiMode = AppAiMode.OFFLINE_ML_KIT,
    val selectedTab: String = "overlay",
    val canDrawOverlays: Boolean = false,
    val hasProjectionToken: Boolean = false,
    val isOverlayRunning: Boolean = false,
    val overlayStatus: String = "Ready over shopping apps",
    val models: List<UserModelProfile> = emptyList(),
    val selectedModelId: String = "",
    val garments: List<GarmentItem> = emptyList(),
    val selectedGarmentId: String = "",
    val savedLooks: List<SavedLook> = emptyList(),
    val measurements: AvatarMeasurements = AvatarMeasurements(),
    val activeCutoutBitmap: Bitmap? = null,
    val activeUserBitmap: Bitmap? = null,
    val renderedTryOnBitmap: Bitmap? = null,
    val lastEngineUsed: TryOnRenderEngine = TryOnRenderEngine.ON_DEVICE_ML_KIT,
    val activePoseSummary: String = "Google ML Kit 5-engine offline vision ready",
    val stylistInsight: String = "",
    val isRendering: Boolean = false,
    val statusMessage: String? = null,
    val showFitGuides: Boolean = false,
    val showBeforeAfter: Boolean = false,
    val compareSplit: Float = 0.55f,
    val autoSpin3D: Boolean = true,
    val zoom3D: Float = 3.05f,
    val geminiApiKey: String = "",
    val geminiImageModel: String = "gemini-nano-banana-2.1",
    val showAiSettings: Boolean = false,
    val aiTestResult: String? = null,
    val isTestingAi: Boolean = false
) {
    val selectedModel: UserModelProfile?
        get() = models.firstOrNull { it.id == selectedModelId } ?: models.firstOrNull()

    val selectedGarment: GarmentItem?
        get() = garments.firstOrNull { it.id == selectedGarmentId } ?: garments.firstOrNull()
}

class AuraDrapeViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val store = WardrobeStore(appContext)
    private val _uiState = MutableStateFlow(AuraDrapeUiState())
    val uiState: StateFlow<AuraDrapeUiState> = _uiState.asStateFlow()

    val shoppingTargets: List<ShoppingAppTarget> = listOf(
        ShoppingAppTarget("Amazon", listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"), "https://www.amazon.in/s?k=womens+dresses", "Browse & Snap"),
        ShoppingAppTarget("Myntra", listOf("com.myntra.android"), "https://www.myntra.com/dresses", "Dresses & Ethnic"),
        ShoppingAppTarget("Flipkart", listOf("com.flipkart.android"), "https://www.flipkart.com/search?q=dresses", "Fashion Deals"),
        ShoppingAppTarget("Ajio", listOf("com.ril.ajio"), "https://www.ajio.com/women-dresses/c/830316007", "Editorial Cuts"),
        ShoppingAppTarget("Zara", listOf("com.inditex.zara"), "https://www.zara.com", "Runway Edit"),
        ShoppingAppTarget("Nykaa Fashion", listOf("com.fsn.nds"), "https://www.nykaafashion.com", "Designer Wear")
    )

    init {
        loadInitialData()
        observeOverlayBus()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val models = store.loadModels()
                val garments = store.loadGarments()
                val looks = store.loadSavedLooks()
                val measurements = store.loadMeasurements()
                val activeModelId = store.getActiveModelId()
                    ?.takeIf { id -> models.any { it.id == id } }
                    ?: models.firstOrNull()?.id.orEmpty()
                val activeGarmentId = store.getActiveGarmentId()
                    ?.takeIf { id -> garments.any { it.id == id } }
                    ?: garments.firstOrNull()?.id.orEmpty()

                object {
                    val m = models
                    val g = garments
                    val l = looks
                    val meas = measurements
                    val mid = activeModelId
                    val gid = activeGarmentId
                    val dark = store.getDarkMode(false)
                    val mode = store.getAiMode()
                    val key = store.getGeminiApiKey()
                    val gModel = store.getGeminiImageModel()
                }
            }

            _uiState.update {
                it.copy(
                    isDark = loaded.dark,
                    aiMode = loaded.mode,
                    canDrawOverlays = Settings.canDrawOverlays(appContext),
                    hasProjectionToken = ScreenSnapBus.projectionResultData != null,
                    isOverlayRunning = ScreenSnapBus.overlayRunning.value,
                    models = loaded.m,
                    selectedModelId = loaded.mid,
                    garments = loaded.g,
                    selectedGarmentId = loaded.gid,
                    savedLooks = loaded.l,
                    measurements = loaded.meas,
                    geminiApiKey = loaded.key,
                    geminiImageModel = loaded.gModel
                )
            }
            composeOnDevicePreview()
        }
    }

    private fun observeOverlayBus() {
        viewModelScope.launch {
            ScreenSnapBus.overlayRunning.collect { running ->
                _uiState.update { it.copy(isOverlayRunning = running) }
            }
        }
        viewModelScope.launch {
            ScreenSnapBus.projectionReady.collect { ready ->
                _uiState.update { it.copy(hasProjectionToken = ready) }
            }
        }
        viewModelScope.launch {
            ScreenSnapBus.overlayStatus.collect { msg ->
                _uiState.update { it.copy(overlayStatus = msg) }
            }
        }
        viewModelScope.launch {
            ScreenSnapBus.garmentVersion.collect { version ->
                if (version > 0L) {
                    reloadAfterExternalCapture()
                }
            }
        }
        viewModelScope.launch {
            ScreenSnapBus.openTargetTab.collect { target ->
                if (!target.isNullOrBlank()) {
                    ScreenSnapBus.consumeOpenTab()
                    _uiState.update { it.copy(selectedTab = target) }
                }
            }
        }
    }

    private fun reloadAfterExternalCapture() {
        viewModelScope.launch {
            val (garments, models) = withContext(Dispatchers.IO) {
                store.loadGarments() to store.loadModels()
            }
            val latestGarmentId = store.getActiveGarmentId() ?: garments.firstOrNull()?.id.orEmpty()
            val latestModelId = store.getActiveModelId() ?: models.firstOrNull()?.id.orEmpty()
            _uiState.update {
                it.copy(
                    garments = garments,
                    models = models,
                    selectedGarmentId = latestGarmentId,
                    selectedModelId = latestModelId
                )
            }
            composeOnDevicePreview()
        }
    }

    fun refreshPermissions() {
        _uiState.update {
            it.copy(
                canDrawOverlays = Settings.canDrawOverlays(appContext),
                hasProjectionToken = ScreenSnapBus.projectionResultData != null,
                isOverlayRunning = ScreenSnapBus.overlayRunning.value
            )
        }
    }

    fun selectTab(tab: String) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDark
        store.setDarkMode(next)
        _uiState.update { it.copy(isDark = next) }
    }

    fun setAiMode(mode: AppAiMode) {
        store.setAiMode(mode)
        _uiState.update {
            it.copy(
                aiMode = mode,
                statusMessage = when (mode) {
                    AppAiMode.OFFLINE_ML_KIT -> "Switched to Offline Mode (100% On-Device Google ML Kit)"
                    AppAiMode.ONLINE_GEMINI -> "Switched to Online Mode (ML Kit + Gemini Cloud AI)"
                }
            )
        }
    }

    fun runActiveTryOn() {
        when (_uiState.value.aiMode) {
            AppAiMode.OFFLINE_ML_KIT -> recalibrateAndRenderOfflineMlKit()
            AppAiMode.ONLINE_GEMINI -> generateWithGeminiAi()
        }
    }

    fun onProjectionPermissionGranted(resultCode: Int, data: Intent?) {
        ScreenSnapBus.setProjectionGrant(resultCode, data)
        refreshPermissions()
        if (Settings.canDrawOverlays(appContext) && data != null) {
            startOverlayService(appContext)
        }
    }

    fun startOverlayService(context: Context) {
        val intent = Intent(context, ShoppingOverlayService::class.java).apply {
            action = ShoppingOverlayService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopOverlayService(context: Context) {
        val intent = Intent(context, ShoppingOverlayService::class.java).apply {
            action = ShoppingOverlayService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun selectGarment(garmentId: String) {
        store.setActiveGarmentId(garmentId)
        _uiState.update {
            it.copy(
                selectedGarmentId = garmentId,
                stylistInsight = it.garments.firstOrNull { g -> g.id == garmentId }?.aiStylistNote.orEmpty()
            )
        }
        composeOnDevicePreview()
    }

    fun selectModel(modelId: String) {
        store.setActiveModelId(modelId)
        _uiState.update { it.copy(selectedModelId = modelId) }
        composeOnDevicePreview()
    }

    fun importUserPhoto(bitmap: Bitmap, label: String = "My Photo") {
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Running ML Kit Pose, Face & Silhouette scan...") }
            val (created, syncedMeas, models) = withContext(Dispatchers.Default) {
                val c = store.saveUserPhotoModel(label, bitmap)
                Triple(c, store.loadMeasurements(), store.loadModels())
            }
            _uiState.update {
                it.copy(
                    models = models,
                    selectedModelId = created.id,
                    measurements = syncedMeas,
                    activePoseSummary = created.mlPoseSummary,
                    selectedTab = "studio",
                    statusMessage = created.mlPoseSummary.ifBlank { "Photo calibrated via ML Kit Offline" }
                )
            }
            composeOnDevicePreview()
        }
    }

    fun recalibrateAndRenderOfflineMlKit() {
        val model = _uiState.value.selectedModel ?: return
        val garment = _uiState.value.selectedGarment ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Running Google ML Kit Pose & Person Mask...") }
            val result = withContext(Dispatchers.Default) {
                val userBmp = store.decodeBitmap(model.photoPath) ?: return@withContext null
                val cutBmp = store.decodeBitmap(garment.cutOutPath) ?: return@withContext null
                val analysis = MlKitOnDeviceEngine.analyzeUserBodyPhoto(
                    bitmap = userBmp,
                    baseMeasurements = _uiState.value.measurements,
                    fallbackAnchors = model.anchors
                )
                if (!model.isBuiltInMannequin) {
                    store.updateCustomModelAnchors(model.id, analysis.calibratedAnchors)
                }
                store.saveMeasurements(analysis.syncedMeasurements)
                val tryOn = ClothWarpEngine.composeOnDeviceTryOn(
                    userBitmap = userBmp,
                    garmentBitmap = cutBmp,
                    anchors = analysis.calibratedAnchors,
                    category = garment.category,
                    personMask = analysis.personMaskBitmap
                )
                analysis.personMaskBitmap?.recycle()
                Triple(analysis, Triple(userBmp, cutBmp, tryOn), model.id)
            }
            if (result != null) {
                val (analysis, bitmaps, modelId) = result
                val updatedModels = _uiState.value.models.map {
                    if (it.id == modelId) it.copy(anchors = analysis.calibratedAnchors, mlPoseSummary = analysis.summary) else it
                }
                _uiState.update {
                    it.copy(
                        models = updatedModels,
                        measurements = analysis.syncedMeasurements,
                        activePoseSummary = analysis.summary,
                        activeUserBitmap = bitmaps.first,
                        activeCutoutBitmap = bitmaps.second,
                        renderedTryOnBitmap = bitmaps.third,
                        lastEngineUsed = TryOnRenderEngine.ON_DEVICE_ML_KIT,
                        isRendering = false,
                        statusMessage = analysis.summary
                    )
                }
            } else {
                _uiState.update { it.copy(isRendering = false) }
            }
        }
    }

    fun importDressBitmap(bitmap: Bitmap, sourceLabel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Isolating dress from $sourceLabel...") }
            val created = withContext(Dispatchers.Default) {
                store.saveCapturedGarment(name = "", sourceApp = sourceLabel, rawBitmap = bitmap)
            }
            val garments = withContext(Dispatchers.IO) { store.loadGarments() }
            _uiState.update {
                it.copy(
                    garments = garments,
                    selectedGarmentId = created.id,
                    stylistInsight = created.aiStylistNote,
                    selectedTab = "studio",
                    statusMessage = "Isolated ${created.category.label} (${created.primaryColorHex})"
                )
            }
            composeOnDevicePreview()
        }
    }

    fun updateActiveAnchors(transform: (TorsoFitAnchors) -> TorsoFitAnchors) {
        val current = _uiState.value.selectedModel ?: return
        val updatedAnchors = transform(current.anchors)
        val updatedModels = _uiState.value.models.map {
            if (it.id == current.id) it.copy(anchors = updatedAnchors) else it
        }
        _uiState.update { it.copy(models = updatedModels) }
        if (!current.isBuiltInMannequin) {
            viewModelScope.launch(Dispatchers.IO) {
                store.updateCustomModelAnchors(current.id, updatedAnchors)
            }
        }
        composeOnDevicePreview()
    }

    fun applyBodyPreset(preset: BodyBuildPreset) {
        updateMeasurements {
            it.copy(
                heightCm = preset.heightCm,
                shoulderScale = preset.shoulderRatio,
                bustScale = preset.bustRatio,
                waistScale = preset.waistRatio,
                hipScale = preset.hipRatio
            )
        }
    }

    fun updateMeasurements(transform: (AvatarMeasurements) -> AvatarMeasurements) {
        val next = transform(_uiState.value.measurements)
        _uiState.update { it.copy(measurements = next) }
        viewModelScope.launch(Dispatchers.IO) { store.saveMeasurements(next) }
    }

    fun setPose(pose: AvatarPose) = updateMeasurements { it.copy(pose = pose) }
    fun setSkinTone(skin: SkinTonePreset) = updateMeasurements { it.copy(skinTone = skin) }
    fun toggleFitGuides() = _uiState.update { it.copy(showFitGuides = !it.showFitGuides) }
    fun toggleBeforeAfter() = _uiState.update { it.copy(showBeforeAfter = !it.showBeforeAfter) }
    fun setCompareSplit(v: Float) = _uiState.update { it.copy(compareSplit = v.coerceIn(0.05f, 0.95f)) }
    fun toggleAutoSpin3D() = _uiState.update { it.copy(autoSpin3D = !it.autoSpin3D) }
    fun setZoom3D(v: Float) = _uiState.update { it.copy(zoom3D = v.coerceIn(2.0f, 4.4f)) }

    fun composeOnDevicePreview() {
        val model = _uiState.value.selectedModel ?: return
        val garment = _uiState.value.selectedGarment ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true) }
            val triple = withContext(Dispatchers.Default) {
                val userBmp = store.decodeBitmap(model.photoPath)
                val cutBmp = store.decodeBitmap(garment.cutOutPath)
                val maskBmp = model.personMaskPath.takeIf { it.isNotBlank() }?.let { store.decodeBitmap(it) }
                val tryOn = if (userBmp != null && cutBmp != null) {
                    ClothWarpEngine.composeOnDeviceTryOn(
                        userBitmap = userBmp,
                        garmentBitmap = cutBmp,
                        anchors = model.anchors,
                        category = garment.category,
                        personMask = maskBmp
                    )
                } else {
                    null
                }
                maskBmp?.recycle()
                Triple(userBmp, cutBmp, tryOn)
            }
            _uiState.update {
                it.copy(
                    activeUserBitmap = triple.first,
                    activeCutoutBitmap = triple.second,
                    renderedTryOnBitmap = triple.third,
                    lastEngineUsed = TryOnRenderEngine.ON_DEVICE_ML_KIT,
                    activePoseSummary = model.mlPoseSummary.ifBlank { it.activePoseSummary },
                    stylistInsight = it.stylistInsight.ifBlank { garment.aiStylistNote },
                    isRendering = false
                )
            }
        }
    }

    fun generateWithGeminiAi() {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        val garment = state.selectedGarment ?: return
        if (state.geminiApiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    showAiSettings = true,
                    statusMessage = "Add your Gemini API key for Nano Banana 2.1 generative try-on"
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRendering = true,
                    statusMessage = "Generating studio fit via ${state.geminiImageModel}..."
                )
            }
            val userBmp = state.activeUserBitmap ?: withContext(Dispatchers.IO) { store.decodeBitmap(model.photoPath) }
            val dressBmp = state.activeCutoutBitmap ?: withContext(Dispatchers.IO) { store.decodeBitmap(garment.cutOutPath) }
            if (userBmp == null || dressBmp == null) {
                _uiState.update { it.copy(isRendering = false, statusMessage = "Could not load images for try-on") }
                return@launch
            }

            val resp = GeminiTryOnClient.generateVirtualTryOn(
                apiKey = state.geminiApiKey,
                modelId = state.geminiImageModel,
                userPhoto = userBmp,
                garmentPhoto = dressBmp,
                garmentName = garment.name,
                measurements = state.measurements
            )
            if (resp.success && resp.renderedBitmap != null) {
                _uiState.update {
                    it.copy(
                        renderedTryOnBitmap = resp.renderedBitmap,
                        lastEngineUsed = TryOnRenderEngine.GEMINI_AI,
                        stylistInsight = resp.stylistText.ifBlank { garment.aiStylistNote },
                        isRendering = false,
                        statusMessage = "Generated via ${state.geminiImageModel}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isRendering = false,
                        stylistInsight = resp.stylistText.ifBlank { it.stylistInsight },
                        statusMessage = resp.errorMessage ?: "Switched cleanly to On-Device Mesh AI"
                    )
                }
            }
        }
    }

    fun requestGeminiStyleNotes() {
        val state = _uiState.value
        val garment = state.selectedGarment ?: return
        val cut = state.activeCutoutBitmap ?: return
        if (state.geminiApiKey.isBlank()) {
            _uiState.update { it.copy(showAiSettings = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Consulting Gemini 4 Hydrogen stylist...") }
            val res = GeminiTryOnClient.analyzeGarmentAndFit(
                apiKey = state.geminiApiKey,
                garmentPhoto = cut,
                garment = garment,
                measurements = state.measurements
            )
            res.onSuccess { note ->
                withContext(Dispatchers.IO) { store.updateGarmentStylistNote(garment.id, note) }
                _uiState.update {
                    it.copy(
                        stylistInsight = note,
                        statusMessage = "Updated stylist notes"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Stylist check failed") }
            }
        }
    }

    fun saveCurrentLookToWardrobe() {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        val garment = state.selectedGarment ?: return
        val rendered = state.renderedTryOnBitmap ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.saveRenderResult(
                    garment = garment,
                    model = model,
                    engine = state.lastEngineUsed,
                    renderedBitmap = rendered,
                    stylistSummary = state.stylistInsight.ifBlank { garment.aiStylistNote }
                )
            }
            val updated = withContext(Dispatchers.IO) { store.loadSavedLooks() }
            _uiState.update {
                it.copy(
                    savedLooks = updated,
                    statusMessage = "Saved to Wardrobe Looks"
                )
            }
        }
    }

    fun deleteLook(lookId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteSavedLook(lookId) }
            val updated = withContext(Dispatchers.IO) { store.loadSavedLooks() }
            _uiState.update { it.copy(savedLooks = updated) }
        }
    }

    fun shareCurrentRender(context: Context) {
        val bmp = _uiState.value.renderedTryOnBitmap ?: return
        shareBitmap(context, bmp, _uiState.value.selectedGarment?.name ?: "AuraDrape Look")
    }

    fun shareBitmap(context: Context, bmp: Bitmap, title: String) {
        viewModelScope.launch {
            val uri: Uri? = withContext(Dispatchers.IO) {
                runCatching {
                    val outDir = File(context.cacheDir, "camera").apply { mkdirs() }
                    val file = File(outDir, "auradrape_share_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
            if (uri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "Styled with AuraDrape AI: $title")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share AuraDrape Look"))
            }
        }
    }

    fun openAiSettings(show: Boolean) {
        _uiState.update { it.copy(showAiSettings = show, aiTestResult = null) }
    }

    fun saveAiSettings(apiKey: String, imageModel: String) {
        store.setGeminiApiKey(apiKey)
        store.setGeminiImageModel(imageModel)
        _uiState.update {
            it.copy(
                geminiApiKey = apiKey.trim(),
                geminiImageModel = imageModel,
                showAiSettings = false,
                statusMessage = if (apiKey.isNotBlank()) "Gemini AI ($imageModel) enabled" else "Using On-Device AI"
            )
        }
    }

    fun testGeminiConnection(keyToTest: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingAi = true, aiTestResult = "Contacting Gemini 4 Hydrogen...") }
            val res = GeminiTryOnClient.testApiKey(keyToTest)
            _uiState.update {
                it.copy(
                    isTestingAi = false,
                    aiTestResult = res.fold(
                        onSuccess = { msg -> "Connected: $msg" },
                        onFailure = { e -> "Error: ${e.message}" }
                    )
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
