package com.auradrape.tryon.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.GarmentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GeminiTryOnResponse(
    val success: Boolean,
    val renderedBitmap: Bitmap? = null,
    val stylistText: String = "",
    val errorMessage: String? = null
)

object GeminiTryOnClient {

    private const val INTERACTIONS_V1_URL = "https://generativelanguage.googleapis.com/v1/interactions"
    private const val INTERACTIONS_V1BETA_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"

    private val IMAGE_MODEL_FALLBACKS = listOf(
        "gemini-nano-banana-2.1",
        "gemini-3.1-flash-lite-image",
        "gemini-3-pro-image"
    )

    private val TEXT_MODEL_FALLBACKS = listOf(
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite"
    )

    suspend fun generateVirtualTryOn(
        apiKey: String,
        modelId: String,
        userPhoto: Bitmap,
        garmentPhoto: Bitmap,
        garmentName: String,
        measurements: AvatarMeasurements
    ): GeminiTryOnResponse = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext GeminiTryOnResponse(
                success = false,
                errorMessage = "Add a Gemini API key in AI Settings to enable cloud Nano Banana 2.1 try-on."
            )
        }

        runCatching {
            val userB64 = encodeScaledJpegBase64(userPhoto, 960, 88)
            val dressB64 = encodeScaledPngOrJpegBase64(garmentPhoto, 960)

            val prompt = buildString {
                append("Perform realistic editorial virtual try-on. ")
                append("Image 1 is the wearer/model photo. Image 2 is the garment ($garmentName). ")
                append("Dress the exact person from Image 1 in the exact garment from Image 2 with natural ")
                append("fabric folds, accurate neckline, realistic shoulder and waist tailoring ")
                append("(height ${measurements.heightCm.toInt()} cm), natural lighting, shadows, and clean studio realism. ")
                append("Preserve the person's face, hair, identity, skin tone, arms, pose, and background completely. ")
                append("Return the dressed full-body/portrait image plus one short 2-sentence styling note.")
            }

            val candidates = (listOf(modelId.ifBlank { "gemini-nano-banana-2.1" }) + IMAGE_MODEL_FALLBACKS).distinct()
            var lastError: Throwable? = null

            for (candidateModel in candidates) {
                val body = JSONObject().apply {
                    put("model", candidateModel)
                    put(
                        "input",
                        JSONArray().apply {
                            put(JSONObject().put("type", "text").put("text", prompt))
                            put(
                                JSONObject()
                                    .put("type", "image")
                                    .put("mime_type", "image/jpeg")
                                    .put("data", userB64)
                            )
                            put(
                                JSONObject()
                                    .put("type", "image")
                                    .put("mime_type", "image/png")
                                    .put("data", dressB64)
                            )
                        }
                    )
                    put(
                        "response_modalities",
                        JSONArray().put("TEXT").put("IMAGE")
                    )
                    put(
                        "generation_config",
                        JSONObject().put(
                            "image_config",
                            JSONObject()
                                .put("aspect_ratio", "3:4")
                                .put("image_size", "1K")
                        )
                    )
                }

                try {
                    val rawResp = postWithVersionFallback(apiKey, body)
                    val extracted = parseInteractionOutputs(rawResp)
                    if (extracted.renderedBitmap != null) {
                        return@withContext extracted
                    }
                } catch (ex: Throwable) {
                    lastError = ex
                    // Retry next candidate only if model/route unavailable or overloaded
                    val msg = ex.message.orEmpty().lowercase()
                    val retryable = "404" in msg || "not found" in msg || "unavailable" in msg || "503" in msg || "429" in msg
                    if (!retryable) throw ex
                }
            }
            GeminiTryOnResponse(
                success = false,
                errorMessage = lastError?.message
                    ?: "Cloud model unavailable on this key right now. Using ML Kit Offline AI."
            )
        }.getOrElse { ex ->
            GeminiTryOnResponse(
                success = false,
                errorMessage = ex.message ?: "Gemini request failed"
            )
        }
    }

    suspend fun analyzeGarmentAndFit(
        apiKey: String,
        garmentPhoto: Bitmap,
        garment: GarmentItem,
        measurements: AvatarMeasurements
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key not configured"))
        }
        runCatching {
            val dressB64 = encodeScaledPngOrJpegBase64(garmentPhoto, 768)
            val prompt = "You are a luxury fashion stylist. Inspect this garment (${garment.name}, " +
                "palette ${garment.primaryColorHex}). Wearer profile: height ${measurements.heightCm.toInt()} cm, " +
                "waist factor ${"%.2f".format(measurements.waistScale)}, hip factor ${"%.2f".format(measurements.hipScale)}. " +
                "Respond in 3 crisp lines: (1) Fabric & cut summary, (2) Fit advice, (3) Footwear/accessory pairing."

            var lastErr: Throwable? = null
            for (modelName in TEXT_MODEL_FALLBACKS) {
                val body = JSONObject().apply {
                    put("model", modelName)
                    put(
                        "input",
                        JSONArray().apply {
                            put(JSONObject().put("type", "text").put("text", prompt))
                            put(
                                JSONObject()
                                    .put("type", "image")
                                    .put("mime_type", "image/png")
                                    .put("data", dressB64)
                            )
                        }
                    )
                }
                try {
                    val rawResp = postWithVersionFallback(apiKey, body)
                    val parsed = parseInteractionOutputs(rawResp)
                    return@runCatching parsed.stylistText.ifBlank {
                        "Tailored ${garment.category.label} with balanced silhouette proportions."
                    }
                } catch (ex: Throwable) {
                    lastErr = ex
                }
            }
            throw (lastErr ?: IllegalStateException("Stylist model unavailable"))
        }
    }

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter API key first"))
        runCatching {
            var lastErr: Throwable? = null
            for (modelName in TEXT_MODEL_FALLBACKS) {
                val body = JSONObject().apply {
                    put("model", modelName)
                    put("input", "Reply with only: AuraDrape AI Ready")
                }
                try {
                    val resp = postWithVersionFallback(apiKey, body)
                    val parsed = parseInteractionOutputs(resp)
                    return@runCatching parsed.stylistText.ifBlank { "Connected ($modelName)" }
                } catch (ex: Throwable) {
                    lastErr = ex
                }
            }
            throw (lastErr ?: IllegalStateException("Cloud model unavailable"))
        }
    }

    private fun postWithVersionFallback(apiKey: String, payload: JSONObject): JSONObject {
        return try {
            postJson(INTERACTIONS_V1_URL, apiKey, payload)
        } catch (ex: Throwable) {
            val msg = ex.message.orEmpty().lowercase()
            if ("404" in msg || "not found" in msg) {
                postJson(INTERACTIONS_V1BETA_URL, apiKey, payload)
            } else {
                throw ex
            }
        }
    }

    private fun postJson(endpointUrl: String, apiKey: String, payload: JSONObject): JSONObject {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }
        try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: "HTTP $code: ${text.take(180)}"
                throw IllegalStateException(errMsg)
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseInteractionOutputs(root: JSONObject): GeminiTryOnResponse {
        val texts = ArrayList<String>()
        var foundBitmap: Bitmap? = null

        fun inspectContentArray(contentArr: JSONArray?) {
            if (contentArr == null) return
            for (i in 0 until contentArr.length()) {
                val item = contentArr.optJSONObject(i) ?: continue
                when (item.optString("type")) {
                    "text" -> {
                        val t = item.optString("text")
                        if (t.isNotBlank()) texts.add(t.trim())
                    }
                    "image" -> {
                        val b64 = item.optString("data")
                        if (b64.isNotBlank() && foundBitmap == null) {
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            foundBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                }
            }
        }

        // Canonical Interactions API v1: steps array with model_output.content
        val steps = root.optJSONArray("steps")
        if (steps != null) {
            for (s in 0 until steps.length()) {
                val step = steps.optJSONObject(s) ?: continue
                if (step.optString("type") == "model_output" || step.has("content")) {
                    inspectContentArray(step.optJSONArray("content"))
                }
            }
        }
        // Fallback for flat outputs field if returned by SDK proxy/adapter
        inspectContentArray(root.optJSONArray("outputs"))

        return GeminiTryOnResponse(
            success = foundBitmap != null,
            renderedBitmap = foundBitmap,
            stylistText = texts.joinToString("\n").trim()
        )
    }

    private fun encodeScaledJpegBase64(src: Bitmap, maxDim: Int, quality: Int): String {
        val scaled = scaleBitmap(src, maxDim)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== src && !scaled.isRecycled) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun encodeScaledPngOrJpegBase64(src: Bitmap, maxDim: Int): String {
        val scaled = scaleBitmap(src, maxDim)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
        if (scaled !== src && !scaled.isRecycled) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val scale = maxDim.toFloat() / maxSide.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(32),
            (src.height * scale).toInt().coerceAtLeast(32),
            true
        )
    }
}
