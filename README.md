# AuraDrape

**Overlay-enabled AI Virtual Try-On & 3D Avatar Dressing Studio for Android**, built in the Biennale / AuraDial Liquid Glass editorial design language.

## Core Features

- **System Overlay Over Shopping Apps (`SYSTEM_ALERT_WINDOW` + `MediaProjection`)**
  - Floats a draggable frosted-berry `AD` orb over Amazon, Myntra, Flipkart, Ajio, Zara, Nykaa Fashion, or any browser.
  - Supports **Snap & Crop** (freeze-frame marquee box around any garment), **Quick Try-On**, and direct Android **Share Sheet (`ACTION_SEND` `image/*`)** + Camera + Photo Picker imports.
- **Offline Mode — 5-Engine Google ML Kit On-Device AI (Zero Internet)**
  - **ML Kit Subject Segmentation** (`play-services-mlkit-subject-segmentation`): Neural foreground garment isolation with perceptual flood-fill fallback.
  - **ML Kit Accurate 33-Keypoint Pose Detection** (`pose-detection-accurate`): Auto-calibrates torso/waist/hem anchors and maps body proportions to the 3D avatar.
  - **ML Kit Selfie Segmentation** (`segmentation-selfie`): Person silhouette masking to contain upper-torso fabric inside body contours.
  - **ML Kit Image Labeling** (`image-labeling`): Offline apparel tag detection, category refinement, and styling summaries.
  - **ML Kit Face Detection** (`play-services-mlkit-face-detection`): Neckline chin guard and cheek skin-tone sampling synced to the 3D mannequin.
- **Online Mode — Gemini Cloud AI (`/v1/interactions`)**
  - Supports reference-guided photorealistic image synthesis (`gemini-nano-banana-2.1`, `gemini-3.1-flash-lite-image`, `gemini-3-pro-image`) and stylist fit advice (`gemini-4-hydrogen`, `gemini-3.5-flash-lite`) with automatic `v1` / `v1beta` and model-cascade fallbacks when a Google AI Studio key is configured.
- **Interactive 3D OpenGL ES Humanoid Avatar & Photo Mesh Warping**
  - Touch-rotatable 360° OpenGL ES 2.0 3D avatar wearing UV-mapped snapped dress shells, with real-time morphing for size presets (`Petite XS`–`Plus XL`), height, shoulders, bust, waist, hips, poses, and skin tones.
  - 16×16 parametric `drawBitmapMesh` cloth draping with interactive Before/After split slider.

## Build & Verify

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Requires Android SDK 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`). Release builds look for upload signing credentials in `../.playstore-keystore/keystore.properties` outside the repository.
