package com.auradrape.tryon.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ClothWarpEngine {

    const val MESH_COLS = 16
    const val MESH_ROWS = 16

    /**
     * Computes a parametric 2D cloth draping vertex mesh over user torso anchors.
     * Supports bust contouring, waist pinch, skirt/hem flare, and subtle fabric fold waves.
     */
    fun computeDrapedMeshVertices(
        canvasWidth: Float,
        canvasHeight: Float,
        anchors: TorsoFitAnchors,
        category: GarmentCategory,
        cols: Int = MESH_COLS,
        rows: Int = MESH_ROWS
    ): FloatArray {
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        val leftX = (anchors.shoulderLeftX.coerceIn(0.05f, 0.70f)) * canvasWidth
        val rightX = (anchors.shoulderRightX.coerceIn(anchors.shoulderLeftX + 0.14f, 0.95f)) * canvasWidth
        val centerX = (leftX + rightX) * 0.5f
        val shoulderSpan = (rightX - leftX).coerceAtLeast(canvasWidth * 0.18f)

        val topY = anchors.shoulderY.coerceIn(0.06f, 0.55f) * canvasHeight
        val waistY = anchors.waistY.coerceIn(anchors.shoulderY + 0.10f, 0.75f) * canvasHeight
        val effectiveHemFraction = when (category) {
            GarmentCategory.TOP_BLOUSE, GarmentCategory.OUTERWEAR ->
                anchors.waistY + (anchors.hemY - anchors.waistY) * 0.42f
            GarmentCategory.GOWN_MAXI ->
                (anchors.hemY + 0.11f).coerceAtMost(0.95f)
            else -> anchors.hemY
        }.coerceIn(anchors.waistY + 0.10f, 0.96f)
        val bottomY = effectiveHemFraction * canvasHeight

        val waistFactor = ((waistY - topY) / (bottomY - topY).coerceAtLeast(1f)).coerceIn(0.20f, 0.78f)
        val waistScale = anchors.waistPinch.coerceIn(0.62f, 1.15f)
        val hipScale = when (category) {
            GarmentCategory.TOP_BLOUSE -> 1.03f
            GarmentCategory.OUTERWEAR -> 1.06f
            GarmentCategory.GOWN_MAXI -> anchors.hipFlare.coerceIn(1.05f, 1.60f)
            else -> anchors.hipFlare.coerceIn(0.92f, 1.48f)
        }

        var idx = 0
        for (row in 0..rows) {
            val v = row.toFloat() / rows.toFloat()
            val widthMult = when {
                v <= waistFactor -> {
                    val t = v / waistFactor
                    // Soft cosine curve from shoulders to waist
                    val ease = (1f - cos(t * PI.toFloat())) * 0.5f
                    val bustBump = sin(t * PI.toFloat()) * 0.045f
                    1.0f + (waistScale - 1.0f) * ease + bustBump
                }
                else -> {
                    val t = (v - waistFactor) / (1f - waistFactor).coerceAtLeast(0.01f)
                    val ease = sin(t * PI.toFloat() * 0.5f)
                    waistScale + (hipScale - waistScale) * ease
                }
            }

            val rowHalfW = (shoulderSpan * 0.5f) * widthMult
            val baseY = topY + (bottomY - topY) * v

            for (col in 0..cols) {
                val u = col.toFloat() / cols.toFloat()
                val signedU = (u - 0.5f) * 2f

                // Collar dip along center neckline at top rows & drape ripple near hem
                val necklineDip = if (v < 0.18f) {
                    (1f - v / 0.18f) * (1f - signedU * signedU) * (bottomY - topY) * 0.032f
                } else {
                    0f
                }
                val hemDrape = if (v > waistFactor) {
                    val t = (v - waistFactor) / (1f - waistFactor).coerceAtLeast(0.01f)
                    sin(u * PI.toFloat() * 5f) * (bottomY - topY) * 0.010f * t
                } else {
                    0f
                }

                val px = centerX + signedU * rowHalfW
                val py = baseY + necklineDip + hemDrape
                verts[idx++] = px
                verts[idx++] = py
            }
        }
        return verts
    }

    /**
     * Composites a cleanly extracted garment bitmap onto a user or mannequin photo
     * using mesh cloth warping, optional ML Kit person silhouette occlusion masking,
     * torso drop shadows, and fold depth shading.
     */
    fun composeOnDeviceTryOn(
        userBitmap: Bitmap,
        garmentBitmap: Bitmap,
        anchors: TorsoFitAnchors,
        category: GarmentCategory,
        personMask: Bitmap? = null
    ): Bitmap {
        val targetW = 768
        val aspect = userBitmap.height.toFloat() / userBitmap.width.toFloat().coerceAtLeast(1f)
        val targetH = (targetW * aspect).toInt().coerceIn(768, 1180)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val scaledUser = Bitmap.createScaledBitmap(userBitmap, targetW, targetH, true)
        canvas.drawBitmap(scaledUser, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (scaledUser !== userBitmap && !scaledUser.isRecycled) scaledUser.recycle()

        val meshVerts = computeDrapedMeshVertices(
            canvasWidth = targetW.toFloat(),
            canvasHeight = targetH.toFloat(),
            anchors = anchors,
            category = category
        )

        // Render garment + fold lighting onto isolated cloth layer so we can cleanly apply ML Kit person masking
        val clothLayer = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val clothCanvas = Canvas(clothLayer)

        // Subtle torso shadow behind cloth perimeter
        val shadowVerts = meshVerts.copyOf()
        for (i in shadowVerts.indices step 2) {
            shadowVerts[i] += 6f
            shadowVerts[i + 1] += 12f
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (anchors.shadowIntensity.coerceIn(0f, 0.7f) * 255).toInt()
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0f, 0f, 0f, 0f, 18f,
                        0f, 0f, 0f, 0f, 10f,
                        0f, 0f, 0f, 0f, 14f,
                        0f, 0f, 0f, 0.65f, 0f
                    )
                )
            )
        }
        clothCanvas.drawBitmapMesh(
            garmentBitmap,
            MESH_COLS,
            MESH_ROWS,
            shadowVerts,
            0,
            null,
            0,
            shadowPaint
        )

        // Harmonized main fabric drape pass
        val brightness = anchors.lightingBlend.coerceIn(0.75f, 1.15f)
        val garmentPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix().apply { setScale(brightness, brightness, brightness, 1f) }
            )
        }
        clothCanvas.drawBitmapMesh(
            garmentBitmap,
            MESH_COLS,
            MESH_ROWS,
            meshVerts,
            0,
            null,
            0,
            garmentPaint
        )

        // Soft studio cylindrical torso sheen / side vignette confined to garment alpha
        val shadeOverlay = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val shadeCanvas = Canvas(shadeOverlay)
        shadeCanvas.drawBitmapMesh(
            garmentBitmap,
            MESH_COLS,
            MESH_ROWS,
            meshVerts,
            0,
            null,
            0,
            Paint(Paint.ANTI_ALIAS_FLAG)
        )
        val cx = ((anchors.shoulderLeftX + anchors.shoulderRightX) * 0.5f) * targetW
        val span = ((anchors.shoulderRightX - anchors.shoulderLeftX) * 0.65f * targetW).coerceAtLeast(80f)
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            shader = LinearGradient(
                cx - span,
                0f,
                cx + span,
                0f,
                intArrayOf(
                    Color.argb(64, 14, 10, 16),
                    Color.argb(26, 255, 248, 250),
                    Color.argb(68, 14, 10, 16)
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        shadeCanvas.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), sheenPaint)
        clothCanvas.drawBitmap(shadeOverlay, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        shadeOverlay.recycle()

        // Apply ML Kit Selfie Segmentation occlusion above waist so upper-body sleeves/straps stay inside body edge
        if (personMask != null && !personMask.isRecycled) {
            val scaledMask = Bitmap.createScaledBitmap(personMask, targetW, targetH, true)
            val upperMask = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(upperMask)
            maskCanvas.drawBitmap(scaledMask, 0f, 0f, null)
            if (scaledMask !== personMask && !scaledMask.isRecycled) scaledMask.recycle()
            // Allow skirt flare below hips to keep full drape silhouette cleanly
            val skirtZoneTop = (anchors.waistY.coerceIn(0.3f, 0.7f) * targetH)
            maskCanvas.drawRect(
                0f,
                skirtZoneTop,
                targetW.toFloat(),
                targetH.toFloat(),
                Paint().apply {
                    shader = LinearGradient(
                        0f, skirtZoneTop, 0f, skirtZoneTop + targetH * 0.14f,
                        Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP
                    )
                }
            )
            clothCanvas.drawBitmap(
                upperMask,
                0f,
                0f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
            )
            upperMask.recycle()
        }

        canvas.drawBitmap(clothLayer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        clothLayer.recycle()

        return output
    }
}
