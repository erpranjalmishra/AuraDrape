package com.auradrape.tryon.domain

import android.graphics.Bitmap
import com.auradrape.tryon.ml.MlKitOnDeviceEngine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ExtractedGarment(
    val cutoutBitmap: Bitmap,
    val category: GarmentCategory,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val waistTaper: Float,
    val hemFlare: Float,
    val necklineDepth: Float,
    val widthProfile: FloatArray,
    val suggestedName: String? = null,
    val stylistSummary: String = ""
)

data class GarmentShapeMetrics(
    val category: GarmentCategory,
    val waistTaper: Float,
    val hemFlare: Float,
    val necklineDepth: Float
)

object GarmentExtractor {

    private const val MAX_WORK_DIM = 512

    /**
     * Full on-device ML Kit Subject Segmentation + Image Labeling extraction,
     * with automatic fallback to deterministic perceptual backdrop flood-fill.
     */
    suspend fun extractGarmentCutoutSmart(source: Bitmap): ExtractedGarment {
        val scaled = scaleDownIfNeeded(source, MAX_WORK_DIM)
        val baseFallback = extractGarmentCutout(scaled)
        val mlInsights = MlKitOnDeviceEngine.analyzeAndExtractGarment(scaled, baseFallback.category)
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()

        val neuralFg = mlInsights.subjectCutout
        val finalResult = if (neuralFg != null) {
            val w = neuralFg.width
            val h = neuralFg.height
            val px = IntArray(w * h)
            neuralFg.getPixels(px, 0, w, 0, 0, w, h)
            val bbox = computeForegroundBounds(px, w, h)
            val cw = (bbox[2] - bbox[0] + 1).coerceAtLeast(16)
            val ch = (bbox[3] - bbox[1] + 1).coerceAtLeast(16)
            val tightCut = Bitmap.createBitmap(neuralFg, bbox[0], bbox[1], cw, ch)
            if (tightCut !== neuralFg && !neuralFg.isRecycled) neuralFg.recycle()
            if (!baseFallback.cutoutBitmap.isRecycled) baseFallback.cutoutBitmap.recycle()

            val cPx = IntArray(cw * ch)
            tightCut.getPixels(cPx, 0, cw, 0, 0, cw, ch)
            val profile = computeSilhouetteWidths(cPx, cw, ch, bands = 10)
            val metrics = classifyGarmentProfile(ch.toFloat() / cw.toFloat(), profile)
            val palette = extractDominantPalette(cPx)

            ExtractedGarment(
                cutoutBitmap = tightCut,
                category = mlInsights.suggestedCategory ?: metrics.category,
                primaryColorHex = palette.first,
                secondaryColorHex = palette.second,
                waistTaper = metrics.waistTaper,
                hemFlare = metrics.hemFlare,
                necklineDepth = metrics.necklineDepth,
                widthProfile = profile,
                suggestedName = mlInsights.suggestedName,
                stylistSummary = mlInsights.offlineStylistSummary
            )
        } else {
            baseFallback.copy(
                category = mlInsights.suggestedCategory ?: baseFallback.category,
                suggestedName = mlInsights.suggestedName,
                stylistSummary = mlInsights.offlineStylistSummary
            )
        }
        return finalResult
    }

    fun extractGarmentCutout(source: Bitmap): ExtractedGarment {
        val scaled = scaleDownIfNeeded(source, MAX_WORK_DIM)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        // Skip background flood-fill if image already has clear alpha transparency
        val alreadyTransparentRatio = countTransparentRatio(pixels)
        val outPixels = pixels.copyOf()

        if (alreadyTransparentRatio < 0.08f) {
            val bgRgb = estimateBackdropColor(pixels, w, h)
            val isBg = floodFillBackdropMask(pixels, w, h, bgRgb, threshold = 44.0)
            applyFeatheredAlpha(outPixels, isBg, w, h)
        }

        val bbox = computeForegroundBounds(outPixels, w, h)
        val cropW = (bbox[2] - bbox[0] + 1).coerceAtLeast(16)
        val cropH = (bbox[3] - bbox[1] + 1).coerceAtLeast(16)

        val cropped = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
        val finalCutout = Bitmap.createBitmap(cropped, bbox[0], bbox[1], cropW, cropH)
        if (cropped !== finalCutout) cropped.recycle()
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()

        val cropPixels = IntArray(cropW * cropH)
        finalCutout.getPixels(cropPixels, 0, cropW, 0, 0, cropW, cropH)

        val profile = computeSilhouetteWidths(cropPixels, cropW, cropH, bands = 10)
        val metrics = classifyGarmentProfile(
            aspectHeightOverWidth = cropH.toFloat() / cropW.toFloat(),
            widthProfile = profile
        )
        val (primaryHex, secondaryHex) = extractDominantPalette(cropPixels)

        return ExtractedGarment(
            cutoutBitmap = finalCutout,
            category = metrics.category,
            primaryColorHex = primaryHex,
            secondaryColorHex = secondaryHex,
            waistTaper = metrics.waistTaper,
            hemFlare = metrics.hemFlare,
            necklineDepth = metrics.necklineDepth,
            widthProfile = profile
        )
    }

    internal fun estimateBackdropColor(pixels: IntArray, w: Int, h: Int): IntArray {
        val sampleRs = ArrayList<Int>()
        val sampleGs = ArrayList<Int>()
        val sampleBs = ArrayList<Int>()
        val step = max(1, min(w, h) / 24)
        for (x in 0 until w step step) {
            collectRgb(pixels[x], sampleRs, sampleGs, sampleBs)
            collectRgb(pixels[(h - 1) * w + x], sampleRs, sampleGs, sampleBs)
        }
        for (y in 0 until h step step) {
            collectRgb(pixels[y * w], sampleRs, sampleGs, sampleBs)
            collectRgb(pixels[y * w + (w - 1)], sampleRs, sampleGs, sampleBs)
        }
        if (sampleRs.isEmpty()) return intArrayOf(247, 243, 238)
        sampleRs.sort()
        sampleGs.sort()
        sampleBs.sort()
        val mid = sampleRs.size / 2
        return intArrayOf(sampleRs[mid], sampleGs[mid], sampleBs[mid])
    }

    internal fun floodFillBackdropMask(
        pixels: IntArray,
        w: Int,
        h: Int,
        bgRgb: IntArray,
        threshold: Double
    ): BooleanArray {
        val visited = BooleanArray(w * h)
        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun tryEnqueue(idx: Int) {
            if (visited[idx]) return
            visited[idx] = true
            val px = pixels[idx]
            val a = (px ushr 24) and 0xFF
            if (a < 32 || perceptualColorDistance(px, bgRgb[0], bgRgb[1], bgRgb[2]) <= threshold) {
                isBg[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            tryEnqueue(x)
            tryEnqueue((h - 1) * w + x)
        }
        for (y in 0 until h) {
            tryEnqueue(y * w)
            tryEnqueue(y * w + (w - 1))
        }

        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % w
            val cy = cur / w
            if (cx > 0) tryEnqueue(cur - 1)
            if (cx < w - 1) tryEnqueue(cur + 1)
            if (cy > 0) tryEnqueue(cur - w)
            if (cy < h - 1) tryEnqueue(cur + w)
        }
        return isBg
    }

    internal fun perceptualColorDistance(argb: Int, refR: Int, refG: Int, refB: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val rMean = (r + refR) * 0.5
        val dr = r - refR
        val dg = g - refG
        val db = b - refB
        val weightR = 2.0 + rMean / 256.0
        val weightG = 4.0
        val weightB = 2.0 + (255.0 - rMean) / 256.0
        return sqrt((weightR * dr * dr + weightG * dg * dg + weightB * db * db) / 9.0)
    }

    internal fun computeSilhouetteWidths(
        pixels: IntArray,
        w: Int,
        h: Int,
        bands: Int = 10
    ): FloatArray {
        val profile = FloatArray(bands) { 0.65f }
        if (w <= 0 || h <= 0) return profile
        for (b in 0 until bands) {
            val yStart = (b * h) / bands
            val yEnd = (((b + 1) * h) / bands).coerceAtLeast(yStart + 1)
            var minX = w
            var maxX = -1
            for (y in yStart until yEnd) {
                val rowOff = y * w
                for (x in 0 until w) {
                    val alpha = (pixels[rowOff + x] ushr 24) and 0xFF
                    if (alpha > 80) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                    }
                }
            }
            profile[b] = if (maxX >= minX) {
                ((maxX - minX + 1).toFloat() / w.toFloat()).coerceIn(0.22f, 1.0f)
            } else {
                0.35f
            }
        }
        return profile
    }

    internal fun classifyGarmentProfile(
        aspectHeightOverWidth: Float,
        widthProfile: FloatArray
    ): GarmentShapeMetrics {
        val shoulder = widthProfile.getOrElse(1) { 0.72f }
        val waist = min(widthProfile.getOrElse(3) { 0.58f }, widthProfile.getOrElse(4) { 0.58f })
        val hem = max(widthProfile.getOrElse(8) { 0.85f }, widthProfile.getOrElse(9) { 0.85f })

        val waistTaper = (waist / shoulder.coerceAtLeast(0.30f)).coerceIn(0.62f, 1.08f)
        val hemFlare = (hem / waist.coerceAtLeast(0.30f)).coerceIn(0.90f, 1.65f)
        val topDensity = widthProfile.getOrElse(0) { 0.48f }
        val necklineDepth = (1.0f - topDensity).coerceIn(0.15f, 0.55f)

        val category = when {
            aspectHeightOverWidth >= 1.72f && hemFlare >= 1.16f -> GarmentCategory.GOWN_MAXI
            aspectHeightOverWidth >= 1.32f && hemFlare >= 1.08f -> GarmentCategory.FULL_DRESS
            aspectHeightOverWidth < 1.15f && waistTaper >= 0.88f -> GarmentCategory.OUTERWEAR
            aspectHeightOverWidth < 1.25f -> GarmentCategory.TOP_BLOUSE
            else -> GarmentCategory.CO_ORD
        }
        return GarmentShapeMetrics(
            category = category,
            waistTaper = waistTaper,
            hemFlare = hemFlare,
            necklineDepth = necklineDepth
        )
    }

    private fun applyFeatheredAlpha(pixels: IntArray, isBg: BooleanArray, w: Int, h: Int) {
        for (i in pixels.indices) {
            if (isBg[i]) {
                pixels[i] = pixels[i] and 0x00FFFFFF
            }
        }
        // Soften 1-pixel edge touching removed backdrop
        for (y in 1 until h - 1) {
            val off = y * w
            for (x in 1 until w - 1) {
                val idx = off + x
                if (isBg[idx]) continue
                var bgNeighbors = 0
                if (isBg[idx - 1]) bgNeighbors++
                if (isBg[idx + 1]) bgNeighbors++
                if (isBg[idx - w]) bgNeighbors++
                if (isBg[idx + w]) bgNeighbors++
                if (bgNeighbors > 0) {
                    val alpha = (255 - bgNeighbors * 42).coerceIn(72, 240)
                    pixels[idx] = (alpha shl 24) or (pixels[idx] and 0x00FFFFFF)
                }
            }
        }
    }

    private fun computeForegroundBounds(pixels: IntArray, w: Int, h: Int): IntArray {
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val off = y * w
            for (x in 0 until w) {
                if (((pixels[off + x] ushr 24) and 0xFF) > 64) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) {
            return intArrayOf(w / 8, h / 8, (w * 7) / 8, (h * 7) / 8)
        }
        return intArrayOf(
            max(0, minX - 4),
            max(0, minY - 4),
            min(w - 1, maxX + 4),
            min(h - 1, maxY + 4)
        )
    }

    private fun extractDominantPalette(pixels: IntArray): Pair<String, String> {
        val bins = HashMap<Int, Int>()
        val step = max(1, pixels.size / 1800)
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            if (((px ushr 24) and 0xFF) > 160) {
                val r = ((px ushr 16) and 0xFF) and 0xE0
                val g = ((px ushr 8) and 0xFF) and 0xE0
                val b = (px and 0xFF) and 0xE0
                val key = (r shl 16) or (g shl 8) or b
                bins[key] = (bins[key] ?: 0) + 1
            }
            i += step
        }
        val top = bins.entries.sortedByDescending { it.value }.map { it.key }
        val c1 = top.getOrElse(0) { 0xB80050 }
        val c2 = top.firstOrNull { abs(((it ushr 16) and 0xFF) - ((c1 ushr 16) and 0xFF)) > 32 } ?: 0x23232C
        return formatHex(c1) to formatHex(c2)
    }

    private fun formatHex(rgb: Int): String =
        String.format("#%06X", rgb and 0x00FFFFFF)

    private fun countTransparentRatio(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0f
        var transparent = 0
        val step = max(1, pixels.size / 1000)
        var sampled = 0
        var i = 0
        while (i < pixels.size) {
            sampled++
            if (((pixels[i] ushr 24) and 0xFF) < 32) transparent++
            i += step
        }
        return transparent.toFloat() / sampled.coerceAtLeast(1)
    }

    private fun collectRgb(px: Int, rs: MutableList<Int>, gs: MutableList<Int>, bs: MutableList<Int>) {
        if (((px ushr 24) and 0xFF) < 64) return
        rs.add((px ushr 16) and 0xFF)
        gs.add((px ushr 8) and 0xFF)
        bs.add(px and 0xFF)
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (src.width * ratio).toInt().coerceAtLeast(32)
        val targetH = (src.height * ratio).toInt().coerceAtLeast(32)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }
}
