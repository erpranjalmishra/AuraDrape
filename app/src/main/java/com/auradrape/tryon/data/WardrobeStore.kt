package com.auradrape.tryon.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.AvatarPose
import com.auradrape.tryon.domain.GarmentCategory
import com.auradrape.tryon.domain.GarmentExtractor
import com.auradrape.tryon.domain.GarmentItem
import com.auradrape.tryon.domain.SavedLook
import com.auradrape.tryon.domain.SkinTonePreset
import com.auradrape.tryon.domain.StarterAssetRenderer
import com.auradrape.tryon.domain.TorsoFitAnchors
import com.auradrape.tryon.domain.TryOnRenderEngine
import com.auradrape.tryon.domain.UserModelProfile
import com.auradrape.tryon.ml.MlKitOnDeviceEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class WardrobeStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("auradrape_prefs", Context.MODE_PRIVATE)
    private val rootDir = File(appContext.filesDir, "wardrobe")
    private val modelsDir = File(rootDir, "models")
    private val garmentsDir = File(rootDir, "garments")
    private val rendersDir = File(appContext.filesDir, "renders")
    private val catalogFile = File(rootDir, "catalog.json")

    init {
        rootDir.mkdirs()
        modelsDir.mkdirs()
        garmentsDir.mkdirs()
        rendersDir.mkdirs()
    }

    fun getDarkMode(defaultDark: Boolean = false): Boolean =
        prefs.getBoolean(KEY_DARK_MODE, defaultDark)

    fun setDarkMode(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, dark).apply()
    }

    fun getAiMode(): AppAiMode {
        val raw = prefs.getString(KEY_AI_MODE, AppAiMode.OFFLINE_ML_KIT.name)
        return AppAiMode.entries.firstOrNull { it.name == raw } ?: AppAiMode.OFFLINE_ML_KIT
    }

    fun setAiMode(mode: AppAiMode) {
        prefs.edit().putString(KEY_AI_MODE, mode.name).apply()
    }

    fun getGeminiApiKey(): String =
        prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""

    fun setGeminiApiKey(key: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, key.trim()).apply()
    }

    fun getGeminiImageModel(): String =
        prefs.getString(KEY_GEMINI_IMAGE_MODEL, "gemini-nano-banana-2.1") ?: "gemini-nano-banana-2.1"

    fun setGeminiImageModel(model: String) {
        prefs.edit().putString(KEY_GEMINI_IMAGE_MODEL, model).apply()
    }

    fun getActiveGarmentId(): String? = prefs.getString(KEY_ACTIVE_GARMENT_ID, null)
    fun setActiveGarmentId(id: String) = prefs.edit().putString(KEY_ACTIVE_GARMENT_ID, id).apply()

    fun getActiveModelId(): String? = prefs.getString(KEY_ACTIVE_MODEL_ID, null)
    fun setActiveModelId(id: String) = prefs.edit().putString(KEY_ACTIVE_MODEL_ID, id).apply()

    fun loadModels(): List<UserModelProfile> {
        val starters = StarterAssetRenderer.ensureStarterModels(modelsDir)
        val json = readCatalogJson()
        val customArr = json.optJSONArray("customModels") ?: JSONArray()
        val customs = ArrayList<UserModelProfile>()
        for (i in 0 until customArr.length()) {
            val o = customArr.getJSONObject(i)
            val photoPath = o.getString("photoPath")
            if (File(photoPath).exists()) {
                customs.add(parseUserModel(o))
            }
        }
        return customs + starters
    }

    suspend fun saveUserPhotoModel(label: String, bitmap: Bitmap): UserModelProfile {
        val id = "user_photo_${UUID.randomUUID().toString().take(8)}"
        val file = File(modelsDir, "$id.jpg")
        val maskFile = File(modelsDir, "${id}_mask.png")
        val scaled = scaleForStorage(bitmap, 1024)
        FileOutputStream(file).use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }

        val mlAnalysis = MlKitOnDeviceEngine.analyzeUserBodyPhoto(
            bitmap = scaled,
            baseMeasurements = loadMeasurements()
        )
        var maskPathSaved = ""
        mlAnalysis.personMaskBitmap?.let { maskBmp ->
            FileOutputStream(maskFile).use { maskBmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            maskPathSaved = maskFile.absolutePath
            maskBmp.recycle()
        }
        saveMeasurements(mlAnalysis.syncedMeasurements)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()

        val profile = UserModelProfile(
            id = id,
            label = label.ifBlank { "My Photo Model" },
            isBuiltInMannequin = false,
            photoPath = file.absolutePath,
            anchors = mlAnalysis.calibratedAnchors,
            measurements = mlAnalysis.syncedMeasurements,
            personMaskPath = maskPathSaved,
            mlPoseSummary = mlAnalysis.summary
        )
        val json = readCatalogJson()
        val arr = json.optJSONArray("customModels") ?: JSONArray()
        val next = JSONArray()
        next.put(serializeUserModel(profile))
        for (i in 0 until arr.length()) next.put(arr.getJSONObject(i))
        json.put("customModels", next)
        writeCatalogJson(json)
        setActiveModelId(profile.id)
        return profile
    }

    fun updateCustomModelAnchors(modelId: String, anchors: TorsoFitAnchors) {
        val json = readCatalogJson()
        val arr = json.optJSONArray("customModels") ?: return
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") == modelId) {
                o.put("anchors", serializeAnchors(anchors))
            }
        }
        writeCatalogJson(json)
    }

    fun loadGarments(): List<GarmentItem> {
        val starters = StarterAssetRenderer.ensureStarterGarments(garmentsDir)
        val json = readCatalogJson()
        val arr = json.optJSONArray("capturedGarments") ?: JSONArray()
        val captured = ArrayList<GarmentItem>()
        for (i in 0 until arr.length()) {
            val item = parseGarment(arr.getJSONObject(i))
            if (File(item.cutOutPath).exists()) captured.add(item)
        }
        return captured + starters
    }

    suspend fun saveCapturedGarment(
        name: String,
        sourceApp: String,
        rawBitmap: Bitmap
    ): GarmentItem {
        val id = "dress_${UUID.randomUUID().toString().take(8)}"
        val rawFile = File(garmentsDir, "${id}_raw.jpg")
        val cutFile = File(garmentsDir, "${id}_cut.png")

        val scaled = scaleForStorage(rawBitmap, 1024)
        FileOutputStream(rawFile).use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }

        val extracted = GarmentExtractor.extractGarmentCutoutSmart(scaled)
        FileOutputStream(cutFile).use { extracted.cutoutBitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
        if (scaled !== rawBitmap && !scaled.isRecycled) scaled.recycle()
        extracted.cutoutBitmap.recycle()

        val finalName = name.ifBlank { extracted.suggestedName ?: "${extracted.category.label} Snap" }
        val note = extracted.stylistSummary.ifBlank {
            "Auto-isolated ${extracted.category.label} silhouette (${extracted.primaryColorHex})."
        }
        val item = GarmentItem(
            id = id,
            name = finalName,
            sourceApp = sourceApp.ifBlank { "Shopping Snap" },
            category = extracted.category,
            primaryColorHex = extracted.primaryColorHex,
            secondaryColorHex = extracted.secondaryColorHex,
            necklineDepth = extracted.necklineDepth,
            waistTaper = extracted.waistTaper,
            hemFlare = extracted.hemFlare,
            imagePath = rawFile.absolutePath,
            cutOutPath = cutFile.absolutePath,
            aiStylistNote = note
        )

        val json = readCatalogJson()
        val arr = json.optJSONArray("capturedGarments") ?: JSONArray()
        val next = JSONArray()
        next.put(serializeGarment(item))
        for (i in 0 until arr.length()) next.put(arr.getJSONObject(i))
        json.put("capturedGarments", next)
        writeCatalogJson(json)
        setActiveGarmentId(item.id)
        return item
    }

    fun updateGarmentStylistNote(garmentId: String, note: String) {
        val json = readCatalogJson()
        val arr = json.optJSONArray("capturedGarments") ?: return
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") == garmentId) {
                o.put("aiStylistNote", note)
            }
        }
        writeCatalogJson(json)
    }

    fun saveRenderResult(
        garment: GarmentItem,
        model: UserModelProfile,
        engine: TryOnRenderEngine,
        renderedBitmap: Bitmap,
        stylistSummary: String
    ): SavedLook {
        val id = "look_${UUID.randomUUID().toString().take(8)}"
        val file = File(rendersDir, "$id.jpg")
        val scaled = scaleForStorage(renderedBitmap, 1280)
        FileOutputStream(file).use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (scaled !== renderedBitmap && !scaled.isRecycled) scaled.recycle()

        val look = SavedLook(
            id = id,
            garmentId = garment.id,
            garmentName = garment.name,
            sourceApp = garment.sourceApp,
            modelLabel = model.label,
            engineUsed = engine,
            resultPath = file.absolutePath,
            beforePhotoPath = model.photoPath,
            stylistSummary = stylistSummary
        )
        val json = readCatalogJson()
        val arr = json.optJSONArray("savedLooks") ?: JSONArray()
        val next = JSONArray()
        next.put(serializeLook(look))
        for (i in 0 until arr.length()) next.put(arr.getJSONObject(i))
        json.put("savedLooks", next)
        writeCatalogJson(json)
        return look
    }

    fun loadSavedLooks(): List<SavedLook> {
        val json = readCatalogJson()
        val arr = json.optJSONArray("savedLooks") ?: JSONArray()
        val list = ArrayList<SavedLook>()
        for (i in 0 until arr.length()) {
            val look = parseLook(arr.getJSONObject(i))
            if (File(look.resultPath).exists()) list.add(look)
        }
        return list
    }

    fun deleteSavedLook(lookId: String) {
        val json = readCatalogJson()
        val arr = json.optJSONArray("savedLooks") ?: return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") == lookId) {
                runCatching { File(o.getString("resultPath")).delete() }
            } else {
                next.put(o)
            }
        }
        json.put("savedLooks", next)
        writeCatalogJson(json)
    }

    fun loadMeasurements(): AvatarMeasurements {
        val raw = prefs.getString(KEY_MEASUREMENTS_JSON, null) ?: return AvatarMeasurements()
        return runCatching {
            val o = JSONObject(raw)
            AvatarMeasurements(
                heightCm = o.optDouble("heightCm", 168.0).toFloat(),
                shoulderScale = o.optDouble("shoulderScale", 1.0).toFloat(),
                bustScale = o.optDouble("bustScale", 1.0).toFloat(),
                waistScale = o.optDouble("waistScale", 0.90).toFloat(),
                hipScale = o.optDouble("hipScale", 1.04).toFloat(),
                pose = AvatarPose.entries.firstOrNull { it.name == o.optString("pose") } ?: AvatarPose.RUNWAY,
                skinTone = SkinTonePreset.entries.firstOrNull { it.name == o.optString("skinTone") } ?: SkinTonePreset.WARM_IVORY
            )
        }.getOrDefault(AvatarMeasurements())
    }

    fun saveMeasurements(m: AvatarMeasurements) {
        val o = JSONObject().apply {
            put("heightCm", m.heightCm)
            put("shoulderScale", m.shoulderScale)
            put("bustScale", m.bustScale)
            put("waistScale", m.waistScale)
            put("hipScale", m.hipScale)
            put("pose", m.pose.name)
            put("skinTone", m.skinTone.name)
        }
        prefs.edit().putString(KEY_MEASUREMENTS_JSON, o.toString()).apply()
    }

    fun decodeBitmap(path: String): Bitmap? =
        if (File(path).exists()) BitmapFactory.decodeFile(path) else null

    private fun readCatalogJson(): JSONObject =
        if (catalogFile.exists()) {
            runCatching { JSONObject(catalogFile.readText()) }.getOrDefault(JSONObject())
        } else {
            JSONObject()
        }

    private fun writeCatalogJson(obj: JSONObject) {
        catalogFile.writeText(obj.toString())
    }

    private fun serializeUserModel(m: UserModelProfile): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("label", m.label)
        put("isBuiltInMannequin", m.isBuiltInMannequin)
        put("photoPath", m.photoPath)
        put("personMaskPath", m.personMaskPath)
        put("mlPoseSummary", m.mlPoseSummary)
        put("anchors", serializeAnchors(m.anchors))
    }

    private fun parseUserModel(o: JSONObject): UserModelProfile {
        val a = o.optJSONObject("anchors")
        val anchors = if (a != null) TorsoFitAnchors(
            shoulderLeftX = a.optDouble("shoulderLeftX", 0.32).toFloat(),
            shoulderRightX = a.optDouble("shoulderRightX", 0.68).toFloat(),
            shoulderY = a.optDouble("shoulderY", 0.23).toFloat(),
            waistY = a.optDouble("waistY", 0.45).toFloat(),
            hemY = a.optDouble("hemY", 0.79).toFloat(),
            waistPinch = a.optDouble("waistPinch", 0.80).toFloat(),
            hipFlare = a.optDouble("hipFlare", 1.18).toFloat()
        ) else TorsoFitAnchors()
        return UserModelProfile(
            id = o.getString("id"),
            label = o.getString("label"),
            isBuiltInMannequin = o.optBoolean("isBuiltInMannequin", false),
            photoPath = o.getString("photoPath"),
            anchors = anchors,
            personMaskPath = o.optString("personMaskPath", ""),
            mlPoseSummary = o.optString("mlPoseSummary", "")
        )
    }

    private fun serializeAnchors(a: TorsoFitAnchors): JSONObject = JSONObject().apply {
        put("shoulderLeftX", a.shoulderLeftX)
        put("shoulderRightX", a.shoulderRightX)
        put("shoulderY", a.shoulderY)
        put("waistY", a.waistY)
        put("hemY", a.hemY)
        put("waistPinch", a.waistPinch)
        put("hipFlare", a.hipFlare)
    }

    private fun serializeGarment(g: GarmentItem): JSONObject = JSONObject().apply {
        put("id", g.id)
        put("name", g.name)
        put("sourceApp", g.sourceApp)
        put("category", g.category.name)
        put("primaryColorHex", g.primaryColorHex)
        put("secondaryColorHex", g.secondaryColorHex)
        put("necklineDepth", g.necklineDepth)
        put("waistTaper", g.waistTaper)
        put("hemFlare", g.hemFlare)
        put("imagePath", g.imagePath)
        put("cutOutPath", g.cutOutPath)
        put("aiStylistNote", g.aiStylistNote)
        put("createdAtMs", g.createdAtMs)
    }

    private fun parseGarment(o: JSONObject): GarmentItem = GarmentItem(
        id = o.getString("id"),
        name = o.getString("name"),
        sourceApp = o.optString("sourceApp", "Shopping Snap"),
        category = GarmentCategory.entries.firstOrNull { it.name == o.optString("category") }
            ?: GarmentCategory.FULL_DRESS,
        primaryColorHex = o.optString("primaryColorHex", "#D8005E"),
        secondaryColorHex = o.optString("secondaryColorHex", "#23232C"),
        necklineDepth = o.optDouble("necklineDepth", 0.25).toFloat(),
        waistTaper = o.optDouble("waistTaper", 0.80).toFloat(),
        hemFlare = o.optDouble("hemFlare", 1.20).toFloat(),
        imagePath = o.getString("imagePath"),
        cutOutPath = o.getString("cutOutPath"),
        aiStylistNote = o.optString("aiStylistNote", ""),
        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
    )

    private fun serializeLook(l: SavedLook): JSONObject = JSONObject().apply {
        put("id", l.id)
        put("garmentId", l.garmentId)
        put("garmentName", l.garmentName)
        put("sourceApp", l.sourceApp)
        put("modelLabel", l.modelLabel)
        put("engineUsed", l.engineUsed.name)
        put("resultPath", l.resultPath)
        put("beforePhotoPath", l.beforePhotoPath)
        put("stylistSummary", l.stylistSummary)
        put("createdAtMs", l.createdAtMs)
    }

    private fun parseLook(o: JSONObject): SavedLook = SavedLook(
        id = o.getString("id"),
        garmentId = o.optString("garmentId", ""),
        garmentName = o.getString("garmentName"),
        sourceApp = o.optString("sourceApp", "AuraDrape"),
        modelLabel = o.optString("modelLabel", "Studio Model"),
        engineUsed = TryOnRenderEngine.entries.firstOrNull { it.name == o.optString("engineUsed") }
            ?: TryOnRenderEngine.ON_DEVICE_MESH,
        resultPath = o.getString("resultPath"),
        beforePhotoPath = o.optString("beforePhotoPath", ""),
        stylistSummary = o.optString("stylistSummary", ""),
        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
    )

    private fun scaleForStorage(src: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(32),
            (src.height * ratio).toInt().coerceAtLeast(32),
            true
        )
    }

    companion object {
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_AI_MODE = "ai_mode"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_IMAGE_MODEL = "gemini_image_model"
        private const val KEY_ACTIVE_GARMENT_ID = "active_garment_id"
        private const val KEY_ACTIVE_MODEL_ID = "active_model_id"
        private const val KEY_MEASUREMENTS_JSON = "measurements_json"
    }
}
