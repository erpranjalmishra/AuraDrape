package com.auradrape.tryon.domain

import com.auradrape.tryon.ai.GeminiTryOnClient
import com.auradrape.tryon.ml.MlKitOnDeviceEngine
import com.auradrape.tryon.ml.PoseCalibrationInput
import com.auradrape.tryon.ml.PosePoint
import com.auradrape.tryon.ui.threed.HumanoidMeshBuilder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraDrapeEngineTest {

    @Test
    fun geminiInteractionParserExtractsModelOutputText() {
        val root = JSONObject().apply {
            put(
                "steps",
                JSONArray().put(
                    JSONObject().apply {
                        put("type", "model_output")
                        put(
                            "content",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", "Balanced crimson midi drape for an evening gallery launch.")
                            )
                        )
                    }
                )
            )
        }
        val parsed = GeminiTryOnClient.parseInteractionOutputs(root)
        assertTrue(parsed.stylistText.contains("Balanced crimson midi"))
        assertFalse(parsed.success) // No image block present in text-only fixture
    }

    @Test
    fun threeDimensionalHumanoidAndGarmentShellAreConsistent() {
        val measurements = AvatarMeasurements(
            heightCm = 170f,
            shoulderScale = 1.02f,
            bustScale = 1.04f,
            waistScale = 0.86f,
            hipScale = 1.08f,
            pose = AvatarPose.RUNWAY
        )
        val body = HumanoidMeshBuilder.buildHumanoidBody(measurements)
        val shell = HumanoidMeshBuilder.buildDrapedGarmentShell(
            m = measurements,
            category = GarmentCategory.FULL_DRESS,
            waistTaper = 0.78f,
            hemFlare = 1.28f
        )
        assertTrue(body.vertices.isNotEmpty() && body.indices.isNotEmpty())
        assertTrue(shell.vertices.isNotEmpty() && shell.indices.isNotEmpty())
        val vCount = shell.vertices.size / HumanoidMeshBuilder.STRIDE_FLOATS
        for (i in 0 until vCount) {
            val u = shell.vertices[i * HumanoidMeshBuilder.STRIDE_FLOATS + 6]
            val v = shell.vertices[i * HumanoidMeshBuilder.STRIDE_FLOATS + 7]
            assertTrue("UV u out of range: $u", u in 0f..1f)
            assertTrue("UV v out of range: $v", v in 0f..1f)
        }
    }

    @Test
    fun backdropFloodFillRemovesOuterStudioWhiteButPreservesInteriorWhiteTrim() {
        // 5x5 grid: border is white studio backdrop (0xFFFFFFFF), ring at distance 1 is crimson dress,
        // center (2,2) is white pearl embroidery inside the dress which must stay opaque!
        val w = 5
        val h = 5
        val pixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        val dress = 0xFFC20B4D.toInt()
        for (y in 1..3) {
            for (x in 1..3) {
                pixels[y * w + x] = dress
            }
        }
        pixels[2 * w + 2] = 0xFFFFFFFF.toInt() // interior white pearl detail

        val mask = GarmentExtractor.floodFillBackdropMask(
            pixels = pixels,
            w = w,
            h = h,
            bgRgb = intArrayOf(255, 255, 255),
            threshold = 30.0
        )

        // Corners and edges belong to backdrop
        assertTrue(mask[0])
        assertTrue(mask[4])
        // Dress ring and trapped center white pearl must NOT be masked out
        assertFalse(mask[1 * w + 1])
        assertFalse(mask[2 * w + 2])
    }

    @Test
    fun garmentProfileClassifierIdentifiesMaxiGownVsTopVsCoat() {
        val gownProfile = floatArrayOf(0.45f, 0.72f, 0.65f, 0.52f, 0.50f, 0.62f, 0.75f, 0.85f, 0.92f, 0.96f)
        val gownMetrics = GarmentExtractor.classifyGarmentProfile(
            aspectHeightOverWidth = 1.85f,
            widthProfile = gownProfile
        )
        assertEquals(GarmentCategory.GOWN_MAXI, gownMetrics.category)
        assertTrue(gownMetrics.waistTaper < 0.75f)
        assertTrue(gownMetrics.hemFlare > 1.5f)

        val topProfile = floatArrayOf(0.55f, 0.80f, 0.78f, 0.74f, 0.72f, 0.73f, 0.74f, 0.75f, 0.76f, 0.76f)
        val topMetrics = GarmentExtractor.classifyGarmentProfile(
            aspectHeightOverWidth = 1.05f,
            widthProfile = topProfile
        )
        assertEquals(GarmentCategory.OUTERWEAR, topMetrics.category)
    }

    @Test
    fun drapedMeshVerticesStayWithinCanvasAndCinchWaistBelowShoulders() {
        val anchors = TorsoFitAnchors(
            shoulderLeftX = 0.30f,
            shoulderRightX = 0.70f,
            shoulderY = 0.20f,
            waistY = 0.45f,
            hemY = 0.80f,
            waistPinch = 0.75f,
            hipFlare = 1.25f
        )
        val verts = ClothWarpEngine.computeDrapedMeshVertices(
            canvasWidth = 1000f,
            canvasHeight = 1000f,
            anchors = anchors,
            category = GarmentCategory.FULL_DRESS,
            cols = 16,
            rows = 16
        )
        assertEquals(17 * 17 * 2, verts.size)

        // All X/Y points remain strictly inside canvas bounds
        for (i in verts.indices step 2) {
            assertTrue("X out of bounds: ${verts[i]}", verts[i] in 0f..1000f)
            assertTrue("Y out of bounds: ${verts[i + 1]}", verts[i + 1] in 0f..1000f)
        }

        // Compare top row width vs waist-band width vs hem row width
        val rowStride = 17 * 2
        val shoulderWidth = verts[16 * 2] - verts[0]
        val waistRow = 7 * rowStride
        val waistWidth = verts[waistRow + 16 * 2] - verts[waistRow]
        val hemRow = 16 * rowStride
        val hemWidth = verts[hemRow + 16 * 2] - verts[hemRow]

        assertTrue("Waist ($waistWidth) should cinch narrower than shoulders ($shoulderWidth)", waistWidth < shoulderWidth)
        assertTrue("Hem ($hemWidth) should flare wider than waist ($waistWidth)", hemWidth > waistWidth)
    }

    @Test
    fun mlKitPoseCalibrationMapsJointsToTorsoAnchorsAnd3dMeasurements() {
        val input = PoseCalibrationInput(
            leftShoulder = PosePoint(650f, 240f),
            rightShoulder = PosePoint(350f, 240f),
            leftHip = PosePoint(610f, 520f),
            rightHip = PosePoint(390f, 520f),
            leftKnee = PosePoint(600f, 760f),
            rightKnee = PosePoint(400f, 760f),
            leftAnkle = PosePoint(600f, 920f),
            rightAnkle = PosePoint(400f, 920f),
            chinBottomNormY = 0.18f,
            imageWidth = 1000,
            imageHeight = 1000
        )
        val (anchors, meas) = MlKitOnDeviceEngine.computePoseCalibration(
            input = input,
            baseMeasurements = AvatarMeasurements(),
            fallback = TorsoFitAnchors()
        )
        assertTrue(anchors.shoulderLeftX < 0.35f)
        assertTrue(anchors.shoulderRightX > 0.65f)
        assertEquals(0.24f, anchors.shoulderY, 0.01f)
        assertTrue(anchors.waistY in 0.40f..0.48f)
        assertEquals(0.76f, anchors.hemY, 0.01f)
        assertTrue(meas.shoulderScale in 0.84f..1.22f)
    }

    @Test
    fun mlKitLabelAndSkinToneMappersClassifyGarmentAndComplexion() {
        val (cat, name) = MlKitOnDeviceEngine.classifyLabelsAndName(
            labels = listOf("Silk", "Evening gown", "Formal wear"),
            fallbackCategory = GarmentCategory.CO_ORD
        )
        assertEquals(GarmentCategory.GOWN_MAXI, cat)
        assertTrue(name != null && name.contains("gown", ignoreCase = true))

        val darkTone = MlKitOnDeviceEngine.matchNearestSkinTone(95, 55, 38)
        assertEquals(SkinTonePreset.ESPRESSO, darkTone)
        val lightTone = MlKitOnDeviceEngine.matchNearestSkinTone(242, 214, 198)
        assertEquals(SkinTonePreset.PORCELAIN, lightTone)
    }
}
