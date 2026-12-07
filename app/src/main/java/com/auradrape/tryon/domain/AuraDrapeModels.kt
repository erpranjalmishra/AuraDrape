package com.auradrape.tryon.domain

enum class AppAiMode(val label: String, val subtitle: String) {
    OFFLINE_ML_KIT(
        "Offline Mode",
        "100% on-device Google ML Kit neural vision + 3D model (no internet)"
    ),
    ONLINE_GEMINI(
        "Online Mode",
        "Google ML Kit pre-fit + Gemini Nano Banana 2.1 cloud synthesis"
    )
}

enum class GarmentCategory(val label: String) {
    FULL_DRESS("Full Dress"),
    TOP_BLOUSE("Top / Kurta"),
    OUTERWEAR("Blazer / Coat"),
    GOWN_MAXI("Gown / Maxi"),
    CO_ORD("Co-ord Set")
}

enum class TryOnRenderEngine(val label: String) {
    ON_DEVICE_ML_KIT("ML Kit On-Device AI"),
    ON_DEVICE_MESH("On-Device Mesh AI"),
    INTERACTIVE_3D("3D Avatar Drape"),
    GEMINI_AI("Gemini Nano Banana 2.1")
}

enum class BodyBuildPreset(
    val label: String,
    val heightCm: Float,
    val shoulderRatio: Float,
    val bustRatio: Float,
    val waistRatio: Float,
    val hipRatio: Float
) {
    PETITE_XS("Petite XS", 158f, 0.86f, 0.85f, 0.76f, 0.86f),
    SLIM_S("Slim S", 165f, 0.94f, 0.92f, 0.84f, 0.94f),
    ATHLETIC_M("Athletic M", 170f, 1.04f, 1.00f, 0.92f, 0.98f),
    CURVY_L("Curvy L", 168f, 1.00f, 1.08f, 0.96f, 1.14f),
    PLUS_XL("Plus XL", 172f, 1.10f, 1.18f, 1.08f, 1.22f)
}

enum class AvatarPose(val label: String) {
    RUNWAY("Editorial Runway"),
    RELAXED("Relaxed A-Pose"),
    HIP_TILT("Showroom Pivot")
}

enum class SkinTonePreset(val label: String, val argb: Long, val glRgb: Triple<Float, Float, Float>) {
    PORCELAIN("Porcelain", 0xFFF3D7C7, Triple(0.95f, 0.84f, 0.78f)),
    WARM_IVORY("Warm Ivory", 0xFFE6BE9E, Triple(0.90f, 0.75f, 0.62f)),
    GOLDEN_WHEAT("Golden Wheat", 0xFFD29D74, Triple(0.82f, 0.62f, 0.45f)),
    CARAMEL("Caramel", 0xFFB57A54, Triple(0.71f, 0.48f, 0.33f)),
    UMBER("Warm Umber", 0xFF8C563A, Triple(0.55f, 0.34f, 0.23f)),
    ESPRESSO("Deep Espresso", 0xFF5D3624, Triple(0.36f, 0.21f, 0.14f))
}

data class AvatarMeasurements(
    val heightCm: Float = 168f,
    val shoulderScale: Float = 1.0f,
    val bustScale: Float = 1.0f,
    val waistScale: Float = 0.90f,
    val hipScale: Float = 1.04f,
    val pose: AvatarPose = AvatarPose.RUNWAY,
    val skinTone: SkinTonePreset = SkinTonePreset.WARM_IVORY
)

data class TorsoFitAnchors(
    val shoulderLeftX: Float = 0.32f,
    val shoulderRightX: Float = 0.68f,
    val shoulderY: Float = 0.23f,
    val waistY: Float = 0.45f,
    val hemY: Float = 0.79f,
    val waistPinch: Float = 0.80f,
    val hipFlare: Float = 1.18f,
    val shadowIntensity: Float = 0.34f,
    val lightingBlend: Float = 0.88f
)

data class GarmentItem(
    val id: String,
    val name: String,
    val sourceApp: String,
    val category: GarmentCategory,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val necklineDepth: Float,
    val waistTaper: Float,
    val hemFlare: Float,
    val imagePath: String,
    val cutOutPath: String,
    val aiStylistNote: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class UserModelProfile(
    val id: String,
    val label: String,
    val isBuiltInMannequin: Boolean,
    val photoPath: String,
    val anchors: TorsoFitAnchors = TorsoFitAnchors(),
    val measurements: AvatarMeasurements = AvatarMeasurements(),
    val personMaskPath: String = "",
    val mlPoseSummary: String = ""
)

data class SavedLook(
    val id: String,
    val garmentId: String,
    val garmentName: String,
    val sourceApp: String,
    val modelLabel: String,
    val engineUsed: TryOnRenderEngine,
    val resultPath: String,
    val beforePhotoPath: String,
    val stylistSummary: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ShoppingAppTarget(
    val name: String,
    val packageNames: List<String>,
    val fallbackUrl: String,
    val tagline: String
)
