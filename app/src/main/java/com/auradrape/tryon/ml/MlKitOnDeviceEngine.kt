package com.auradrape.tryon.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.GarmentCategory
import com.auradrape.tryon.domain.SkinTonePreset
import com.auradrape.tryon.domain.TorsoFitAnchors
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class MlKitGarmentInsights(
    val subjectCutout: Bitmap?,
    val usedSubjectSegmentation: Boolean,
    val detectedLabels: List<String>,
    val suggestedName: String?,
    val suggestedCategory: GarmentCategory?,
    val offlineStylistSummary: String
)

data class MlKitUserBodyAnalysis(
    val calibratedAnchors: TorsoFitAnchors,
    val syncedMeasurements: AvatarMeasurements,
    val personMaskBitmap: Bitmap?,
    val detectedSkinTone: SkinTonePreset?,
    val poseConfidenceScore: Float,
    val landmarksFound: Int,
    val summary: String
)

data class PosePoint(val x: Float, val y: Float)

data class PoseCalibrationInput(
    val leftShoulder: PosePoint?,
    val rightShoulder: PosePoint?,
    val leftHip: PosePoint?,
    val rightHip: PosePoint?,
    val leftKnee: PosePoint?,
    val rightKnee: PosePoint?,
    val leftAnkle: PosePoint?,
    val rightAnkle: PosePoint?,
    val chinBottomNormY: Float? = null,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * Full on-device Google ML Kit vision pipeline suite:
 * 1. Subject Segmentation (Play Services / on-device neural foreground extraction)
 * 2. Pose Detection Accurate (33-keypoint torso & leg landmark calibration)
 * 3. Selfie Segmentation (Person silhouette occlusion mask)
 * 4. Image Labeling (Offline apparel & textile classification)
 * 5. Face Detection (Chin neckline guard + cheek RGB skin tone sampling for 3D avatar)
 */
object MlKitOnDeviceEngine {

    private val subjectOptions by lazy {
        SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
    }

    private val poseOptions by lazy {
        AccuratePoseDetectorOptions.Builder()
            .setDetectorMode(AccuratePoseDetectorOptions.SINGLE_IMAGE_MODE)
            .build()
    }

    private val selfieOptions by lazy {
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
    }

    private val faceOptions by lazy {
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    }

    /**
     * Runs ML Kit Subject Segmentation + ML Kit Image Labeling on any snapped dress image.
     * Falls back gracefully when unbundled GMS subject model is not yet provisioned offline.
     */
    suspend fun analyzeAndExtractGarment(
        bitmap: Bitmap,
        fallbackCategory: GarmentCategory
    ): MlKitGarmentInsights = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        // 1. Try neural Subject Segmentation foreground cutout
        var fgBitmap: Bitmap? = null
        var usedSubjectSeg = false
        runCatching {
            val client = SubjectSegmentation.getClient(subjectOptions)
            val result = client.process(inputImage).await()
            val candidate = result.foregroundBitmap
            if (candidate != null && hasMeaningfulAlpha(candidate)) {
                fgBitmap = candidate
                usedSubjectSeg = true
            }
            client.close()
        }

        // 2. Run bundled ML Kit Image Labeling for category & offline fashion tags
        val rawLabels = ArrayList<String>()
        runCatching {
            val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            val labels = labeler.process(inputImage).await()
            labels.filter { it.confidence >= 0.45f }
                .sortedByDescending { it.confidence }
                .take(6)
                .forEach { rawLabels.add(it.text) }
            labeler.close()
        }

        val refined = classifyLabelsAndName(rawLabels, fallbackCategory)
        val engineTag = if (usedSubjectSeg) "ML Kit Subject AI" else "Edge Vision + ML Labels"
        val labelLine = if (rawLabels.isNotEmpty()) rawLabels.take(4).joinToString(" • ") else refined.first.label
        val note = "[$engineTag] Detected: $labelLine. Cut classified as ${refined.first.label}."

        MlKitGarmentInsights(
            subjectCutout = fgBitmap,
            usedSubjectSegmentation = usedSubjectSeg,
            detectedLabels = rawLabels,
            suggestedName = refined.second,
            suggestedCategory = refined.first,
            offlineStylistSummary = note
        )
    }

    /**
     * Runs bundled ML Kit Accurate Pose Detection + Selfie Person Segmentation + Face Skin-Tone Sampling
     * completely offline on any uploaded user photo or studio model photo.
     */
    suspend fun analyzeUserBodyPhoto(
        bitmap: Bitmap,
        baseMeasurements: AvatarMeasurements,
        fallbackAnchors: TorsoFitAnchors = TorsoFitAnchors()
    ): MlKitUserBodyAnalysis = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)

        // 1. Face Detection -> Chin safety line + skin tone detection
        var chinNormY: Float? = null
        var matchedSkin: SkinTonePreset? = null
        runCatching {
            val faceDetector = FaceDetection.getClient(faceOptions)
            val faces = faceDetector.process(inputImage).await()
            val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            if (primary != null) {
                val box = primary.boundingBox
                chinNormY = (box.bottom.toFloat() / h.toFloat()).coerceIn(0.08f, 0.45f)
                matchedSkin = sampleSkinToneFromFaceBox(bitmap, box.left, box.top, box.right, box.bottom)
            }
            faceDetector.close()
        }

        // 2. Accurate 33-Keypoint Pose Detection -> Exact torso & hem calibration + 3D morph sync
        var anchors = fallbackAnchors
        var poseScore = 0f
        var foundLandmarks = 0
        var measurements = baseMeasurements.let {
            if (matchedSkin != null) it.copy(skinTone = matchedSkin) else it
        }

        runCatching {
            val poseDetector = PoseDetection.getClient(poseOptions)
            val pose = poseDetector.process(inputImage).await()
            val ls = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
            val rs = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
            val lh = pose.getPoseLandmark(PoseLandmark.LEFT_HIP)
            val rh = pose.getPoseLandmark(PoseLandmark.RIGHT_HIP)
            val lk = pose.getPoseLandmark(PoseLandmark.LEFT_KNEE)
            val rk = pose.getPoseLandmark(PoseLandmark.RIGHT_KNEE)
            val la = pose.getPoseLandmark(PoseLandmark.LEFT_ANKLE)
            val ra = pose.getPoseLandmark(PoseLandmark.RIGHT_ANKLE)

            val allPts = listOfNotNull(ls, rs, lh, rh, lk, rk, la, ra)
            foundLandmarks = allPts.size
            if (allPts.isNotEmpty()) {
                poseScore = allPts.map { it.inFrameLikelihood }.average().toFloat()
            }

            if (ls != null && rs != null) {
                val cal = computePoseCalibration(
                    PoseCalibrationInput(
                        leftShoulder = PosePoint(ls.position.x, ls.position.y),
                        rightShoulder = PosePoint(rs.position.x, rs.position.y),
                        leftHip = lh?.position?.let { PosePoint(it.x, it.y) },
                        rightHip = rh?.position?.let { PosePoint(it.x, it.y) },
                        leftKnee = lk?.position?.let { PosePoint(it.x, it.y) },
                        rightKnee = rk?.position?.let { PosePoint(it.x, it.y) },
                        leftAnkle = la?.position?.let { PosePoint(it.x, it.y) },
                        rightAnkle = ra?.position?.let { PosePoint(it.x, it.y) },
                        chinBottomNormY = chinNormY,
                        imageWidth = w,
                        imageHeight = h
                    ),
                    baseMeasurements = measurements,
                    fallback = fallbackAnchors
                )
                anchors = cal.first
                measurements = cal.second
            }
            poseDetector.close()
        }

        // 3. Selfie Person Segmentation -> Alpha occlusion mask for body silhouette bounds
        var personMask: Bitmap? = null
        runCatching {
            val selfieClient = Segmentation.getClient(selfieOptions)
            val segMask = selfieClient.process(inputImage).await()
            val mw = segMask.width
            val mh = segMask.height
            val buf = segMask.buffer
            buf.rewind()
            val argb = IntArray(mw * mh)
            for (i in argb.indices) {
                val conf = buf.float
                val a = (conf.coerceIn(0f, 1f) * 255f).toInt()
                argb[i] = (a shl 24) or 0x00FFFFFF
            }
            personMask = Bitmap.createBitmap(argb, mw, mh, Bitmap.Config.ARGB_8888)
            selfieClient.close()
        }

        val summary = buildString {
            append("ML Kit Offline: ")
            if (foundLandmarks >= 4) {
                append("$foundLandmarks pose joints (${(poseScore * 100).toInt()}%)")
            } else {
                append("Standard torso anchors")
            }
            if (personMask != null) append(" + Person silhouette mask")
            if (matchedSkin != null) append(" + ${matchedSkin.label} skin sync")
        }

        MlKitUserBodyAnalysis(
            calibratedAnchors = anchors,
            syncedMeasurements = measurements,
            personMaskBitmap = personMask,
            detectedSkinTone = matchedSkin,
            poseConfidenceScore = poseScore,
            landmarksFound = foundLandmarks,
            summary = summary
        )
    }

    /**
     * Pure-Kotlin geometry solver turning 2D body joint pixels into TorsoFitAnchors + 3D AvatarMeasurements.
     */
    internal fun computePoseCalibration(
        input: PoseCalibrationInput,
        baseMeasurements: AvatarMeasurements,
        fallback: TorsoFitAnchors
    ): Pair<TorsoFitAnchors, AvatarMeasurements> {
        val ls = input.leftShoulder
        val rs = input.rightShoulder
        if (ls == null || rs == null || input.imageWidth <= 0 || input.imageHeight <= 0) {
            return fallback to baseMeasurements
        }

        val w = input.imageWidth.toFloat()
        val h = input.imageHeight.toFloat()

        // Pad shoulder span slightly outside bone center for outer deltoid garment hang
        val boneLeftX = min(ls.x, rs.x) / w
        val boneRightX = max(ls.x, rs.x) / w
        val boneSpan = (boneRightX - boneLeftX).coerceIn(0.14f, 0.72f)
        val pad = boneSpan * 0.14f
        val shLeft = (boneLeftX - pad).coerceIn(0.06f, 0.65f)
        val shRight = (boneRightX + pad).coerceIn(shLeft + 0.18f, 0.94f)

        val rawShoulderY = ((ls.y + rs.y) * 0.5f) / h
        val chinFloor = input.chinBottomNormY?.plus(0.025f) ?: 0.10f
        val shY = rawShoulderY.coerceIn(chinFloor.coerceAtMost(0.42f), 0.52f)

        val lh = input.leftHip
        val rh = input.rightHip
        val hipY = if (lh != null && rh != null) {
            (((lh.y + rh.y) * 0.5f) / h).coerceIn(shY + 0.14f, 0.76f)
        } else {
            (shY + boneSpan * 0.92f).coerceIn(shY + 0.14f, 0.72f)
        }

        // Waist is naturally ~74% down between shoulders and hips
        val waistY = (shY + (hipY - shY) * 0.72f).coerceIn(shY + 0.10f, hipY)

        // Knee / ankle anchor controls dress hem extent
        val lk = input.leftKnee
        val rk = input.rightKnee
        val kneeY = if (lk != null && rk != null) ((lk.y + rk.y) * 0.5f) / h else (hipY + (hipY - shY) * 0.75f)
        val hemY = kneeY.coerceIn(waistY + 0.14f, 0.92f)

        val hipSpan = if (lh != null && rh != null) {
            (abs(lh.x - rh.x) / w).coerceIn(0.10f, 0.72f)
        } else {
            boneSpan * 0.76f
        }
        val hipToShoulder = (hipSpan / boneSpan.coerceAtLeast(0.12f)).coerceIn(0.65f, 1.35f)
        val computedShoulderScale = (boneSpan / 0.30f).coerceIn(0.84f, 1.22f)
        val computedHipScale = (0.94f * hipToShoulder + 0.10f).coerceIn(0.84f, 1.28f)
        val computedWaistScale = (computedHipScale * 0.84f).coerceIn(0.74f, 1.18f)

        val anchors = fallback.copy(
            shoulderLeftX = shLeft,
            shoulderRightX = shRight,
            shoulderY = shY,
            waistY = waistY,
            hemY = hemY,
            waistPinch = (0.76f + (hipToShoulder - 0.8f) * 0.12f).coerceIn(0.70f, 0.96f),
            hipFlare = (1.12f + (hipToShoulder - 0.8f) * 0.25f).coerceIn(1.04f, 1.42f)
        )
        val syncedMeas = baseMeasurements.copy(
            shoulderScale = computedShoulderScale,
            hipScale = computedHipScale,
            waistScale = computedWaistScale
        )
        return anchors to syncedMeas
    }

    internal fun classifyLabelsAndName(
        labels: List<String>,
        fallbackCategory: GarmentCategory
    ): Pair<GarmentCategory, String?> {
        if (labels.isEmpty()) return fallbackCategory to null
        val lower = labels.map { it.lowercase() }

        val cat = when {
            lower.any { "gown" in it || "wedding" in it || "bridal" in it } -> GarmentCategory.GOWN_MAXI
            lower.any { "coat" in it || "blazer" in it || "jacket" in it || "outerwear" in it || "suit" in it } ->
                GarmentCategory.OUTERWEAR
            lower.any { "dress" in it || "sari" in it || "robe" in it || "skirt" in it } ->
                GarmentCategory.FULL_DRESS
            lower.any { "shirt" in it || "top" in it || "blouse" in it || "jersey" in it || "sweater" in it || "t-shirt" in it } ->
                GarmentCategory.TOP_BLOUSE
            else -> fallbackCategory
        }

        val descriptor = labels.firstOrNull {
            val l = it.lowercase()
            l in setOf("floral", "denim", "silk", "pattern", "formal wear", "lace", "velvet", "plaid", "striped")
        }
        val garmentWord = labels.firstOrNull {
            val l = it.lowercase()
            "dress" in l || "gown" in l || "coat" in l || "jacket" in l || "blazer" in l || "top" in l || "skirt" in l
        } ?: cat.label

        val title = listOfNotNull(descriptor, garmentWord)
            .distinct()
            .joinToString(" ")
            .replaceFirstChar { it.uppercaseChar() }
        return cat to title.takeIf { it.isNotBlank() }
    }

    internal fun matchNearestSkinTone(r: Int, g: Int, b: Int): SkinTonePreset {
        return SkinTonePreset.entries.minByOrNull { preset ->
            val argb = preset.argb.toInt()
            val pr = (argb ushr 16) and 0xFF
            val pg = (argb ushr 8) and 0xFF
            val pb = argb and 0xFF
            val dr = r - pr
            val dg = g - pg
            val db = b - pb
            sqrt((dr * dr + dg * dg + db * db).toDouble())
        } ?: SkinTonePreset.WARM_IVORY
    }

    private fun sampleSkinToneFromFaceBox(
        bmp: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): SkinTonePreset {
        val cx = ((left + right) / 2).coerceIn(0, bmp.width - 1)
        val cy = ((top + bottom) / 2).coerceIn(0, bmp.height - 1)
        val rx = ((right - left) / 6).coerceAtLeast(1)
        val ry = ((bottom - top) / 6).coerceAtLeast(1)

        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0
        for (y in (cy - ry)..(cy + ry) step max(1, ry / 2)) {
            if (y !in 0 until bmp.height) continue
            for (x in (cx - rx)..(cx + rx) step max(1, rx / 2)) {
                if (x !in 0 until bmp.width) continue
                val px = bmp.getPixel(x, y)
                sumR += Color.red(px)
                sumG += Color.green(px)
                sumB += Color.blue(px)
                count++
            }
        }
        if (count == 0) return SkinTonePreset.WARM_IVORY
        return matchNearestSkinTone(sumR / count, sumG / count, sumB / count)
    }

    private fun hasMeaningfulAlpha(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w <= 4 || h <= 4) return false
        var transparent = 0
        var opaque = 0
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val a = (bmp.getPixel(x, y) ushr 24) and 0xFF
                if (a < 30) transparent++ else if (a > 180) opaque++
            }
        }
        val total = (transparent + opaque).coerceAtLeast(1)
        return transparent > total * 0.08f && opaque > total * 0.08f
    }
}
