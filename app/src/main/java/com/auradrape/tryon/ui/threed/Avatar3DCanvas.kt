package com.auradrape.tryon.ui.threed

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.GarmentCategory

@SuppressLint("ClickableViewAccessibility")
@Composable
fun Avatar3DCanvas(
    measurements: AvatarMeasurements,
    garmentCategory: GarmentCategory,
    waistTaper: Float,
    hemFlare: Float,
    garmentBitmap: Bitmap?,
    autoSpin: Boolean,
    zoomDistance: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember { Avatar3DRenderer() }
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

            var prevX = 0f
            var prevY = 0f
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        prevX = event.x
                        prevY = event.y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - prevX
                        val dy = event.y - prevY
                        renderer.yawDegrees = (renderer.yawDegrees + dx * 0.45f) % 360f
                        renderer.pitchDegrees = (renderer.pitchDegrees + dy * 0.25f).coerceIn(-25f, 35f)
                        prevX = event.x
                        prevY = event.y
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                true
            }
        }
    }

    LaunchedEffect(
        measurements, garmentCategory, waistTaper, hemFlare, garmentBitmap, autoSpin, zoomDistance, isDark
    ) {
        renderer.autoSpinEnabled = autoSpin
        renderer.zoomDistance = zoomDistance
        renderer.updateSceneState(
            measurements = measurements,
            category = garmentCategory,
            waistTaper = waistTaper,
            hemFlare = hemFlare,
            garmentBitmap = garmentBitmap,
            darkMode = isDark
        )
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose { glView.onPause() }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier.fillMaxSize()
    )
}
