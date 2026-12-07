package com.auradrape.tryon.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.io.File
import java.io.FileOutputStream

/**
 * Generates bundled high-resolution studio mannequin templates & starter designer dresses
 * so first-launch try-on (2D Photo Mode & 3D Model Mode) works immediately offline.
 */
object StarterAssetRenderer {

    fun ensureStarterModels(modelsDir: File): List<UserModelProfile> {
        modelsDir.mkdirs()
        val specs = listOf(
            Triple("model_ivory_runway", "Studio Model — Warm Ivory", SkinTonePreset.WARM_IVORY) to
                TorsoFitAnchors(0.31f, 0.69f, 0.23f, 0.44f, 0.78f, 0.79f, 1.22f),
            Triple("model_caramel_editorial", "Editorial Model — Caramel", SkinTonePreset.CARAMEL) to
                TorsoFitAnchors(0.30f, 0.70f, 0.24f, 0.45f, 0.79f, 0.82f, 1.26f),
            Triple("model_porcelain_minimal", "Minimal Model — Porcelain", SkinTonePreset.PORCELAIN) to
                TorsoFitAnchors(0.32f, 0.68f, 0.22f, 0.44f, 0.77f, 0.76f, 1.16f)
        )

        return specs.mapIndexed { idx, (info, anchors) ->
            val (id, label, skin) = info
            val file = File(modelsDir, "$id.png")
            if (!file.exists()) {
                val bmp = renderStudioModelBitmap(skin, bgWarm = idx != 2)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                bmp.recycle()
            }
            UserModelProfile(
                id = id,
                label = label,
                isBuiltInMannequin = true,
                photoPath = file.absolutePath,
                anchors = anchors,
                measurements = AvatarMeasurements(
                    heightCm = 166f + idx * 3f,
                    skinTone = skin
                )
            )
        }
    }

    fun ensureStarterGarments(garmentsDir: File): List<GarmentItem> {
        garmentsDir.mkdirs()
        val defs = listOf(
            StarterGarmentDef(
                id = "garment_crimson_midi",
                name = "Crimson Silk Midi Dress",
                source = "Aura Atelier Collection",
                category = GarmentCategory.FULL_DRESS,
                primaryColor = 0xFFC20B4D.toInt(),
                secondaryColor = 0xFF7D002E.toInt(),
                hex1 = "#C20B4D",
                hex2 = "#7D002E",
                waistTaper = 0.76f,
                hemFlare = 1.32f,
                note = "Structured sweetheart neckline with A-line silk drape and waist darting."
            ),
            StarterGarmentDef(
                id = "garment_obsidian_slip",
                name = "Obsidian Velvet Evening Gown",
                source = "Vogue Showroom Drop",
                category = GarmentCategory.GOWN_MAXI,
                primaryColor = 0xFF21212B.toInt(),
                secondaryColor = 0xFF0A0A10.toInt(),
                hex1 = "#21212B",
                hex2 = "#0A0A10",
                waistTaper = 0.74f,
                hemFlare = 1.44f,
                note = "Floor-length velvet silhouette best paired with minimalist heels."
            ),
            StarterGarmentDef(
                id = "garment_emerald_satin",
                name = "Emerald Satin Wrap Dress",
                source = "Atelier Boutique",
                category = GarmentCategory.FULL_DRESS,
                primaryColor = 0xFF0D7A5F.toInt(),
                secondaryColor = 0xFF054536.toInt(),
                hex1 = "#0D7A5F",
                hex2 = "#054536",
                waistTaper = 0.78f,
                hemFlare = 1.24f,
                note = "Bias-cut emerald satin wrap cinching naturally at the high waist."
            ),
            StarterGarmentDef(
                id = "garment_blush_kurta",
                name = "Rose Chanderi Flare Kurta",
                source = "Festive Edit",
                category = GarmentCategory.TOP_BLOUSE,
                primaryColor = 0xFFE37C9D.toInt(),
                secondaryColor = 0xFFB04368.toInt(),
                hex1 = "#E37C9D",
                hex2 = "#B04368",
                waistTaper = 0.84f,
                hemFlare = 1.18f,
                note = "Breathable flared tunic silhouette with subtle zari border piping."
            ),
            StarterGarmentDef(
                id = "garment_champagne_blazer",
                name = "Champagne Double-Breasted Coat",
                source = "Runway Tailoring",
                category = GarmentCategory.OUTERWEAR,
                primaryColor = 0xFFD9C3A3.toInt(),
                secondaryColor = 0xFF9D825D.toInt(),
                hex1 = "#D9C3A3",
                hex2 = "#9D825D",
                waistTaper = 0.88f,
                hemFlare = 1.06f,
                note = "Crisp notched lapels and structured shoulder line for layered outfits."
            )
        )

        return defs.map { def ->
            val cutFile = File(garmentsDir, "${def.id}.png")
            if (!cutFile.exists()) {
                val bmp = renderDesignerGarmentBitmap(def)
                FileOutputStream(cutFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                bmp.recycle()
            }
            GarmentItem(
                id = def.id,
                name = def.name,
                sourceApp = def.source,
                category = def.category,
                primaryColorHex = def.hex1,
                secondaryColorHex = def.hex2,
                necklineDepth = 0.28f,
                waistTaper = def.waistTaper,
                hemFlare = def.hemFlare,
                imagePath = cutFile.absolutePath,
                cutOutPath = cutFile.absolutePath,
                aiStylistNote = def.note
            )
        }
    }

    private data class StarterGarmentDef(
        val id: String,
        val name: String,
        val source: String,
        val category: GarmentCategory,
        val primaryColor: Int,
        val secondaryColor: Int,
        val hex1: String,
        val hex2: String,
        val waistTaper: Float,
        val hemFlare: Float,
        val note: String
    )

    private fun renderStudioModelBitmap(skinTone: SkinTonePreset, bgWarm: Boolean): Bitmap {
        val w = 720
        val h = 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                if (bgWarm) intArrayOf(0xFFF6EFE8.toInt(), 0xFFE9DFD6.toInt(), 0xFFDFD2C7.toInt())
                else intArrayOf(0xFFEEEFF4.toInt(), 0xFFE0E2EC.toInt(), 0xFFD4D6E2.toInt()),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Studio spotlight halo behind model
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.42f, w * 0.58f,
                Color.argb(130, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(w * 0.5f, h * 0.42f, w * 0.58f, haloPaint)

        val skinBase = skinTone.argb.toInt()
        val skinShadow = darkenColor(skinBase, 0.80f)
        val skinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(w * 0.25f, 0f, w * 0.75f, 0f, skinShadow, skinBase, Shader.TileMode.MIRROR)
        }

        // Hair back silhouette
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF20181A.toInt() }
        c.drawOval(w * 0.415f, h * 0.055f, w * 0.585f, h * 0.195f, hairPaint)

        // Head & Neck
        c.drawOval(w * 0.435f, h * 0.068f, w * 0.565f, h * 0.180f, skinPaint)
        c.drawRect(w * 0.468f, h * 0.168f, w * 0.532f, h * 0.232f, skinPaint)

        // Arms
        val leftArm = Path().apply {
            moveTo(w * 0.32f, h * 0.235f)
            lineTo(w * 0.265f, h * 0.46f)
            lineTo(w * 0.29f, h * 0.57f)
            lineTo(w * 0.335f, h * 0.565f)
            lineTo(w * 0.345f, h * 0.44f)
            lineTo(w * 0.365f, h * 0.26f)
            close()
        }
        val rightArm = Path().apply {
            moveTo(w * 0.68f, h * 0.235f)
            lineTo(w * 0.735f, h * 0.46f)
            lineTo(w * 0.71f, h * 0.57f)
            lineTo(w * 0.665f, h * 0.565f)
            lineTo(w * 0.655f, h * 0.44f)
            lineTo(w * 0.635f, h * 0.26f)
            close()
        }
        c.drawPath(leftArm, skinPaint)
        c.drawPath(rightArm, skinPaint)

        // Sculpted Legs
        val leftLeg = Path().apply {
            moveTo(w * 0.38f, h * 0.53f)
            lineTo(w * 0.49f, h * 0.53f)
            lineTo(w * 0.47f, h * 0.92f)
            lineTo(w * 0.42f, h * 0.92f)
            close()
        }
        val rightLeg = Path().apply {
            moveTo(w * 0.51f, h * 0.53f)
            lineTo(w * 0.62f, h * 0.53f)
            lineTo(w * 0.58f, h * 0.92f)
            lineTo(w * 0.53f, h * 0.92f)
            close()
        }
        c.drawPath(leftLeg, skinPaint)
        c.drawPath(rightLeg, skinPaint)

        // Torso Silhouette & Minimalist Neutral Bodysuit Base (clean base for garment draping)
        val torsoPath = Path().apply {
            moveTo(w * 0.325f, h * 0.232f)
            cubicTo(w * 0.39f, h * 0.215f, w * 0.61f, h * 0.215f, w * 0.675f, h * 0.232f)
            lineTo(w * 0.635f, h * 0.34f)
            quadTo(w * 0.59f, h * 0.435f, w * 0.61f, h * 0.49f)
            lineTo(w * 0.635f, h * 0.56f)
            lineTo(w * 0.365f, h * 0.56f)
            lineTo(w * 0.39f, h * 0.49f)
            quadTo(w * 0.41f, h * 0.435f, w * 0.365f, h * 0.34f)
            close()
        }
        c.drawPath(torsoPath, skinPaint)

        val studioFitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h * 0.24f, 0f, h * 0.56f,
                0xFF33313B.toInt(), 0xFF1F1D24.toInt(), Shader.TileMode.CLAMP
            )
        }
        val baseSuit = Path().apply {
            moveTo(w * 0.355f, h * 0.275f)
            quadTo(w * 0.50f, h * 0.305f, w * 0.645f, h * 0.275f)
            lineTo(w * 0.605f, h * 0.435f)
            lineTo(w * 0.632f, h * 0.555f)
            lineTo(w * 0.368f, h * 0.555f)
            lineTo(w * 0.395f, h * 0.435f)
            close()
        }
        c.drawPath(baseSuit, studioFitPaint)

        // Subtle studio floor shadow
        val floorShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 30, 25, 25)
        }
        c.drawOval(w * 0.35f, h * 0.91f, w * 0.65f, h * 0.945f, floorShadow)

        return bmp
    }

    private fun renderDesignerGarmentBitmap(def: StarterGarmentDef): Bitmap {
        val w = 440
        val h = 620
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val garmentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * 0.15f, 0f, w * 0.85f, h.toFloat(),
                intArrayOf(def.primaryColor, lightenColor(def.primaryColor, 1.18f), def.secondaryColor),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val waistHalf = 86f * def.waistTaper
        val hemHalf = (waistHalf * def.hemFlare).coerceIn(92f, 195f)
        val shoulderHalf = 148f
        val cx = w * 0.5f

        val garmentPath = Path().apply {
            // Left strap/shoulder -> dipped neckline -> right strap/shoulder
            moveTo(cx - shoulderHalf, h * 0.06f)
            lineTo(cx - shoulderHalf * 0.52f, h * 0.04f)
            quadTo(cx, h * 0.16f, cx + shoulderHalf * 0.52f, h * 0.04f)
            lineTo(cx + shoulderHalf, h * 0.06f)

            if (def.category == GarmentCategory.OUTERWEAR) {
                lineTo(cx + shoulderHalf + 18f, h * 0.46f)
                lineTo(cx + shoulderHalf * 0.72f, h * 0.46f)
                lineTo(cx + waistHalf, h * 0.38f)
                lineTo(cx + hemHalf, h * 0.84f)
                quadTo(cx, h * 0.88f, cx - hemHalf, h * 0.84f)
                lineTo(cx - waistHalf, h * 0.38f)
                lineTo(cx - shoulderHalf * 0.72f, h * 0.46f)
                lineTo(cx - shoulderHalf - 18f, h * 0.46f)
            } else {
                lineTo(cx + waistHalf * 1.16f, h * 0.24f)
                quadTo(cx + waistHalf, h * 0.36f, cx + waistHalf, h * 0.40f)
                val endY = if (def.category == GarmentCategory.TOP_BLOUSE) h * 0.72f else h * 0.94f
                cubicTo(
                    cx + waistHalf * 1.15f, h * 0.55f,
                    cx + hemHalf * 0.95f, endY - 40f,
                    cx + hemHalf, endY
                )
                quadTo(cx, endY + 18f, cx - hemHalf, endY)
                cubicTo(
                    cx - hemHalf * 0.95f, endY - 40f,
                    cx - waistHalf * 1.15f, h * 0.55f,
                    cx - waistHalf, h * 0.40f
                )
                quadTo(cx - waistHalf, h * 0.36f, cx - waistHalf * 1.16f, h * 0.24f)
            }
            close()
        }
        c.drawPath(garmentPath, garmentPaint)

        // Subtle draped silk pleats along skirt
        val pleatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 0, 0)
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        for (k in -2..2) {
            val sx = cx + k * (waistHalf * 0.28f)
            val ex = cx + k * (hemHalf * 0.34f)
            c.drawLine(sx, h * 0.40f, ex, h * 0.88f, pleatPaint)
        }

        // Crisp waist seam accent
        val beltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(75, 255, 255, 255)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        c.drawLine(cx - waistHalf * 0.92f, h * 0.39f, cx + waistHalf * 0.92f, h * 0.39f, beltPaint)

        return bmp
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lightenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
