package com.auradrape.tryon.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.auradrape.tryon.MainActivity
import com.auradrape.tryon.ai.GeminiTryOnClient
import com.auradrape.tryon.data.WardrobeStore
import com.auradrape.tryon.domain.AppAiMode
import com.auradrape.tryon.domain.ClothWarpEngine
import com.auradrape.tryon.domain.GarmentItem
import com.auradrape.tryon.domain.UserModelProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class ShoppingOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var store: WardrobeStore
    private lateinit var wm: WindowManager

    private var orbView: View? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var cropOverlayView: InteractiveCropOverlayView? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var activeModels: List<UserModelProfile> = emptyList()
    private var modelIdx: Int = 0
    private var lastDressCutout: Bitmap? = null
    private var lastRawSnap: Bitmap? = null
    private var lastGarment: GarmentItem? = null

    private var previewImgView: ImageView? = null
    private var dressThumbView: ImageView? = null
    private var statusTextView: TextView? = null
    private var modelBtnView: TextView? = null
    private var modeBtnView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        store = WardrobeStore(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_NOW -> {
                ensureForeground(hasProjection = mediaProjection != null || ScreenSnapBus.projectionResultData != null)
                initProjectionIfReady()
                triggerScreenCapture(openCropper = true)
                return START_STICKY
            }
        }

        val projData = ScreenSnapBus.projectionResultData
        ensureForeground(hasProjection = projData != null)
        initProjectionIfReady()

        if (!Settings.canDrawOverlays(this)) {
            ScreenSnapBus.updateStatus("Enable Display over other apps")
            stopSelf()
            return START_NOT_STICKY
        }

        activeModels = store.loadModels()
        val savedId = store.getActiveModelId()
        modelIdx = activeModels.indexOfFirst { it.id == savedId }.coerceAtLeast(0)

        if (orbView == null) {
            spawnFloatingOrb()
        }
        ScreenSnapBus.setOverlayRunning(true)
        ScreenSnapBus.updateStatus(
            if (mediaProjection != null) "Overlay ready — tap orb over any dress"
            else "Overlay active — grant Snap permission to capture"
        )
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        removeAllOverlayViews()
        releaseMediaProjection()
        serviceScope.cancel()
        ScreenSnapBus.setOverlayRunning(false)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureForeground(hasProjection: Boolean) {
        val notif = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (hasProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
    }

    private fun initProjectionIfReady() {
        if (mediaProjection != null) return
        val data = ScreenSnapBus.projectionResultData ?: return
        val code = ScreenSnapBus.projectionResultCode
        if (code != Activity.RESULT_OK) return
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = runCatching { mgr.getMediaProjection(code, data) }.getOrNull() ?: return
        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    releaseMediaProjection()
                    ScreenSnapBus.clearProjectionGrant()
                    ScreenSnapBus.updateStatus("Screen capture stopped — re-enable in Overlay Hub")
                }
            }
        }, mainHandler)
        mediaProjection = proj
    }

    private fun spawnFloatingOrb() {
        val dm = resources.displayMetrics
        val sizePx = dp(58)
        val container = FrameLayout(this)

        val circleBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFD8005E.toInt(), 0xFF9C0047.toInt())
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), 0xB8FFFFFF.toInt())
        }

        val label = TextView(this).apply {
            text = "AD"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = circleBg
            elevation = dp(10).toFloat()
        }
        container.addView(label, FrameLayout.LayoutParams(sizePx, sizePx))

        val lp = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - sizePx - dp(12)
            y = (dm.heightPixels * 0.34f).toInt()
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        container.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    lp.x = (startX + dx).coerceIn(0, dm.widthPixels - sizePx)
                    lp.y = (startY + dy).coerceIn(dp(40), dm.heightPixels - sizePx - dp(40))
                    runCatching { wm.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanel()
                    } else {
                        lp.x = if (lp.x + sizePx / 2 < dm.widthPixels / 2) dp(10) else dm.widthPixels - sizePx - dp(10)
                        runCatching { wm.updateViewLayout(container, lp) }
                    }
                    true
                }
                else -> false
            }
        }

        if (runCatching { wm.addView(container, lp) }.isSuccess) {
            orbView = container
            orbParams = lp
        }
    }

    private fun togglePanel() {
        if (panelView != null) {
            removePanel()
        } else {
            openFloatingPanel()
        }
    }

    private fun openFloatingPanel() {
        val dm = resources.displayMetrics
        val panelW = (dm.widthPixels * 0.90f).toInt().coerceAtMost(dp(360))

        val cardBg = GradientDrawable().apply {
            setColor(0xEE14141A.toInt())
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), 0x48FFFFFF.toInt())
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dp(18).toFloat()
        }

        // Top editorial header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "AuraDrape Studio"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = makePillButton("Hide", 0xFF282834.toInt(), Color.WHITE) { removePanel() }
        val activeMode = store.getAiMode()
        val modeBtn = makePillButton(
            text = if (activeMode == AppAiMode.OFFLINE_ML_KIT) "Offline ML Kit" else "Online Gemini",
            bg = if (activeMode == AppAiMode.OFFLINE_ML_KIT) 0xFF1E3A2F.toInt() else 0xFF4A1838.toInt(),
            fg = Color.WHITE
        ) {
            val next = if (store.getAiMode() == AppAiMode.OFFLINE_ML_KIT) AppAiMode.ONLINE_GEMINI else AppAiMode.OFFLINE_ML_KIT
            store.setAiMode(next)
            modeBtnView?.text = if (next == AppAiMode.OFFLINE_ML_KIT) "Offline ML Kit" else "Online Gemini"
            (modeBtnView?.background as? GradientDrawable)?.setColor(
                if (next == AppAiMode.OFFLINE_ML_KIT) 0xFF1E3A2F.toInt() else 0xFF4A1838.toInt()
            )
            statusTextView?.text = if (next == AppAiMode.OFFLINE_ML_KIT) "Offline ML Kit active" else "Online Gemini Cloud active"
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
        }
        modeBtnView = modeBtn
        header.addView(title)
        header.addView(modeBtn)
        header.addView(closeBtn)
        root.addView(header)

        val statusTv = TextView(this).apply {
            text = ScreenSnapBus.overlayStatus.value
            setTextColor(0xFFD0CAD2.toInt())
            textSize = 12f
            setPadding(0, dp(4), 0, dp(10))
        }
        statusTextView = statusTv
        root.addView(statusTv)

        // Side-by-side preview row (Extracted Dress | Dressed Model)
        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170))
        }
        val imgBg1 = GradientDrawable().apply {
            setColor(0xFF1E1E28.toInt())
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0xFF343444.toInt())
        }
        val imgBg2 = GradientDrawable().apply {
            setColor(0xFF1E1E28.toInt())
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0xFFD8005E.toInt())
        }
        val dressIv = ImageView(this).apply {
            background = imgBg1
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(8)
            }
            lastDressCutout?.let { setImageBitmap(it) }
        }
        val tryOnIv = ImageView(this).apply {
            background = imgBg2
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f)
            ScreenSnapBus.latestOverlayPreview.value?.let { setImageBitmap(it) }
        }
        dressThumbView = dressIv
        previewImgView = tryOnIv
        previewRow.addView(dressIv)
        previewRow.addView(tryOnIv)
        root.addView(previewRow)

        // Primary Snap & Isolate CTA row
        val ctaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(6))
        }
        val snapCropBtn = makePillButton("Snap & Crop", 0xFFD8005E.toInt(), Color.WHITE) {
            triggerScreenCapture(openCropper = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        val quickAutoBtn = makePillButton("Quick Try-On", 0xFF9C0047.toInt(), Color.WHITE) {
            triggerScreenCapture(openCropper = false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        ctaRow.addView(snapCropBtn)
        ctaRow.addView(quickAutoBtn)
        root.addView(ctaRow)

        // Secondary controls: Switch User Model | 3D Spin Studio | Exit
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, 0)
        }
        val curModel = activeModels.getOrNull(modelIdx)
        val modelBtn = makePillButton(
            text = "Model: ${curModel?.label?.take(10) ?: "Studio"}",
            bg = 0xFF23232E.toInt(),
            fg = Color.WHITE
        ) {
            if (activeModels.isNotEmpty()) {
                modelIdx = (modelIdx + 1) % activeModels.size
                val m = activeModels[modelIdx]
                store.setActiveModelId(m.id)
                modelBtnView?.text = "Model: ${m.label.take(10)}"
                recomposeLastDressOnModel(m)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(5)
            }
        }
        modelBtnView = modelBtn

        val openStudioBtn = makePillButton("3D Studio", 0xFF6A3277.toInt(), Color.WHITE) {
            ScreenSnapBus.requestOpenTab("studio3d")
            openMainActivity()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
        }

        val stopBtn = makePillButton("Off", 0xFF2E1E24.toInt(), 0xFFFF80A8.toInt()) {
            stopSelf()
        }
        navRow.addView(modelBtn)
        navRow.addView(openStudioBtn)
        navRow.addView(stopBtn)
        root.addView(navRow)

        val lp = WindowManager.LayoutParams(
            panelW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        if (runCatching { wm.addView(root, lp) }.isSuccess) {
            panelView = root
            panelParams = lp
        }
    }

    private fun triggerScreenCapture(openCropper: Boolean) {
        initProjectionIfReady()
        if (mediaProjection == null) {
            statusTextView?.text = "Grant Snap permission in AuraDrape first..."
            ScreenSnapBus.requestOpenTab("overlay")
            openMainActivity()
            return
        }

        // Briefly hide our floating chrome so captured frame shows only the clean shopping app dress
        orbView?.visibility = View.INVISIBLE
        panelView?.visibility = View.INVISIBLE

        mainHandler.postDelayed({
            captureSingleFrame { fullFrame ->
                orbView?.visibility = View.VISIBLE
                panelView?.visibility = View.VISIBLE

                if (fullFrame == null) {
                    statusTextView?.text = "Could not read screen frame. Try again."
                    return@captureSingleFrame
                }
                lastRawSnap = fullFrame

                if (openCropper) {
                    showCropOverlay(fullFrame)
                } else {
                    // Auto-crop generous center garment box from shopping product screen
                    val cropRect = RectF(
                        fullFrame.width * 0.14f,
                        fullFrame.height * 0.14f,
                        fullFrame.width * 0.86f,
                        fullFrame.height * 0.72f
                    )
                    processCroppedDress(fullFrame, cropRect)
                }
            }
        }, 120L)
    }

    private fun captureSingleFrame(onCaptured: (Bitmap?) -> Unit) {
        val proj = mediaProjection ?: run {
            onCaptured(null)
            return
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        val w = dm.widthPixels.coerceAtLeast(360)
        val h = dm.heightPixels.coerceAtLeast(640)
        val density = dm.densityDpi

        releaseVirtualDisplayOnly()
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = proj.createVirtualDisplay(
            "AuraDrapeSnap",
            w,
            h,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )

        var handled = false
        reader.setOnImageAvailableListener({ ir ->
            if (handled) return@setOnImageAvailableListener
            val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            handled = true
            try {
                val plane = img.planes[0]
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                val rowPadding = rowStride - pixelStride * w
                val padded = Bitmap.createBitmap(
                    w + rowPadding / pixelStride,
                    h,
                    Bitmap.Config.ARGB_8888
                )
                padded.copyPixelsFromBuffer(plane.buffer)
                val clean = Bitmap.createBitmap(padded, 0, 0, w, h)
                if (padded !== clean) padded.recycle()
                mainHandler.post {
                    releaseVirtualDisplayOnly()
                    onCaptured(clean)
                }
            } catch (_: Throwable) {
                mainHandler.post {
                    releaseVirtualDisplayOnly()
                    onCaptured(null)
                }
            } finally {
                img.close()
            }
        }, mainHandler)

        // Safety timeout if frame doesn't arrive
        mainHandler.postDelayed({
            if (!handled) {
                handled = true
                releaseVirtualDisplayOnly()
                onCaptured(null)
            }
        }, 1400L)
    }

    private fun showCropOverlay(screenshot: Bitmap) {
        removeCropOverlay()
        removePanel()
        val cropper = InteractiveCropOverlayView(
            context = this,
            screenshot = screenshot,
            onConfirmCrop = { rect ->
                removeCropOverlay()
                openFloatingPanel()
                processCroppedDress(screenshot, rect)
            },
            onCancel = {
                removeCropOverlay()
                openFloatingPanel()
            }
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        if (runCatching { wm.addView(cropper, lp) }.isSuccess) {
            cropOverlayView = cropper
        }
    }

    private fun processCroppedDress(screenshot: Bitmap, cropRect: RectF) {
        statusTextView?.text = "ML Kit Segmenting dress & fitting on model..."
        serviceScope.launch {
            val result = withContext(Dispatchers.Default) {
                val l = cropRect.left.toInt().coerceIn(0, screenshot.width - 32)
                val t = cropRect.top.toInt().coerceIn(0, screenshot.height - 32)
                val r = cropRect.right.toInt().coerceIn(l + 24, screenshot.width)
                val b = cropRect.bottom.toInt().coerceIn(t + 24, screenshot.height)
                val region = Bitmap.createBitmap(screenshot, l, t, r - l, b - t)

                val savedItem = store.saveCapturedGarment(
                    name = "",
                    sourceApp = "Shopping App Overlay",
                    rawBitmap = region
                )
                region.recycle()

                val cut = store.decodeBitmap(savedItem.cutOutPath)
                val model = activeModels.getOrNull(modelIdx) ?: store.loadModels().first()
                val userBmp = store.decodeBitmap(model.photoPath)
                val maskBmp = model.personMaskPath.takeIf { it.isNotBlank() }?.let { store.decodeBitmap(it) }

                val offlineTryOn = if (cut != null && userBmp != null) {
                    ClothWarpEngine.composeOnDeviceTryOn(
                        userBitmap = userBmp,
                        garmentBitmap = cut,
                        anchors = model.anchors,
                        category = savedItem.category,
                        personMask = maskBmp
                    )
                } else {
                    null
                }
                maskBmp?.recycle()

                var finalTryOn = offlineTryOn
                var usedCloud = false
                if (store.getAiMode() == AppAiMode.ONLINE_GEMINI && store.getGeminiApiKey().isNotBlank() && userBmp != null && cut != null) {
                    withContext(Dispatchers.Main) {
                        statusTextView?.text = "Synthesizing Online Gemini Fit..."
                    }
                    val cloudResp = GeminiTryOnClient.generateVirtualTryOn(
                        apiKey = store.getGeminiApiKey(),
                        modelId = store.getGeminiImageModel(),
                        userPhoto = userBmp,
                        garmentPhoto = cut,
                        garmentName = savedItem.name,
                        measurements = store.loadMeasurements()
                    )
                    if (cloudResp.success && cloudResp.renderedBitmap != null) {
                        finalTryOn = cloudResp.renderedBitmap
                        usedCloud = true
                    }
                }
                userBmp?.recycle()
                listOf(savedItem, cut, finalTryOn, usedCloud)
            }

            val item = result[0] as GarmentItem
            val cutBmp = result[1] as Bitmap?
            val tryOnBmp = result[2] as Bitmap?
            val usedCloud = result[3] as Boolean
            lastGarment = item
            lastDressCutout = cutBmp
            dressThumbView?.setImageBitmap(cutBmp)
            previewImgView?.setImageBitmap(tryOnBmp)
            val engineTag = if (usedCloud) "Gemini Online" else "ML Kit Offline"
            val statusMsg = "$engineTag: ${item.name} (${item.primaryColorHex})"
            statusTextView?.text = statusMsg
            ScreenSnapBus.notifyGarmentCaptured(item, tryOnBmp, statusMsg)
        }
    }

    private fun recomposeLastDressOnModel(model: UserModelProfile) {
        val item = lastGarment ?: return
        val cut = lastDressCutout ?: store.decodeBitmap(item.cutOutPath) ?: return
        statusTextView?.text = "Re-draping on ${model.label}..."
        serviceScope.launch {
            val composed = withContext(Dispatchers.Default) {
                val userBmp = store.decodeBitmap(model.photoPath) ?: return@withContext null
                val maskBmp = model.personMaskPath.takeIf { it.isNotBlank() }?.let { store.decodeBitmap(it) }
                val out = ClothWarpEngine.composeOnDeviceTryOn(userBmp, cut, model.anchors, item.category, maskBmp)
                maskBmp?.recycle()
                userBmp.recycle()
                out
            }
            previewImgView?.setImageBitmap(composed)
            statusTextView?.text = "Updated on ${model.label}"
            ScreenSnapBus.notifyGarmentCaptured(item, composed, "Updated on ${model.label}")
        }
    }

    private fun openMainActivity() {
        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(launch)
    }

    private fun removePanel() {
        panelView?.let { runCatching { wm.removeViewImmediate(it) } }
        panelView = null
        panelParams = null
        previewImgView = null
        dressThumbView = null
        statusTextView = null
        modelBtnView = null
        modeBtnView = null
    }

    private fun removeCropOverlay() {
        cropOverlayView?.let { runCatching { wm.removeViewImmediate(it) } }
        cropOverlayView = null
    }

    private fun removeAllOverlayViews() {
        removeCropOverlay()
        removePanel()
        orbView?.let { runCatching { wm.removeViewImmediate(it) } }
        orbView = null
        orbParams = null
    }

    private fun releaseVirtualDisplayOnly() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
    }

    private fun releaseMediaProjection() {
        releaseVirtualDisplayOnly()
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun makePillButton(text: String, bg: Int, fg: Int, onClick: () -> Unit): TextView {
        val pill = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), 0x2EFFFFFF.toInt())
        }
        return TextView(this).apply {
            this.text = text
            setTextColor(fg)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = pill
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun createNotificationChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "AuraDrape Shopping Overlay",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating dress capture orb active over shopping apps."
        }
        mgr.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snapIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ShoppingOverlayService::class.java).setAction(ACTION_CAPTURE_NOW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, ShoppingOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("AuraDrape Overlay Active")
            .setContentText("Tap the floating berry orb over any shopping app to try on a dress.")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Snap Dress", snapIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    /**
     * Full-screen interactive crop reticle over the frozen shopping screenshot.
     * Drag the frame or corners around the dress, then tap Isolate & Dress Now.
     */
    private class InteractiveCropOverlayView(
        context: Context,
        private val screenshot: Bitmap,
        private val onConfirmCrop: (RectF) -> Unit,
        private val onCancel: () -> Unit
    ) : FrameLayout(context) {

        private val cropRect = RectF(
            screenshot.width * 0.16f,
            screenshot.height * 0.16f,
            screenshot.width * 0.84f,
            screenshot.height * 0.72f
        )

        private val dimPaint = Paint().apply { color = 0x99000000.toInt() }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF2A7A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        private var activeHandle = 0 // 0=move center, 1=TL, 2=BR
        private var lastX = 0f
        private var lastY = 0f

        init {
            setWillNotDraw(false)
            val canvasView = object : View(context) {
                override fun onDraw(canvas: Canvas) {
                    super.onDraw(canvas)
                    val sx = width.toFloat() / screenshot.width.coerceAtLeast(1)
                    val sy = height.toFloat() / screenshot.height.coerceAtLeast(1)
                    canvas.drawBitmap(screenshot, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)

                    val viewRect = RectF(
                        cropRect.left * sx,
                        cropRect.top * sy,
                        cropRect.right * sx,
                        cropRect.bottom * sy
                    )
                    // 4 dimmed scrim regions around selected dress frame
                    canvas.drawRect(0f, 0f, width.toFloat(), viewRect.top, dimPaint)
                    canvas.drawRect(0f, viewRect.bottom, width.toFloat(), height.toFloat(), dimPaint)
                    canvas.drawRect(0f, viewRect.top, viewRect.left, viewRect.bottom, dimPaint)
                    canvas.drawRect(viewRect.right, viewRect.top, width.toFloat(), viewRect.bottom, dimPaint)

                    canvas.drawRoundRect(viewRect, 24f, 24f, borderPaint)
                    canvas.drawCircle(viewRect.left, viewRect.top, 20f, cornerPaint)
                    canvas.drawCircle(viewRect.right, viewRect.bottom, 20f, cornerPaint)
                }

                override fun onTouchEvent(event: MotionEvent): Boolean {
                    val sx = width.toFloat() / screenshot.width.coerceAtLeast(1)
                    val sy = height.toFloat() / screenshot.height.coerceAtLeast(1)
                    val vx = event.x / sx
                    val vy = event.y / sy
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            lastX = vx
                            lastY = vy
                            val distTl = abs(vx - cropRect.left) + abs(vy - cropRect.top)
                            val distBr = abs(vx - cropRect.right) + abs(vy - cropRect.bottom)
                            activeHandle = when {
                                distTl < 90f / sx -> 1
                                distBr < 90f / sx -> 2
                                else -> 0
                            }
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = vx - lastX
                            val dy = vy - lastY
                            when (activeHandle) {
                                1 -> {
                                    cropRect.left = (cropRect.left + dx).coerceIn(0f, cropRect.right - 100f)
                                    cropRect.top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - 100f)
                                }
                                2 -> {
                                    cropRect.right = (cropRect.right + dx).coerceIn(cropRect.left + 100f, screenshot.width.toFloat())
                                    cropRect.bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + 100f, screenshot.height.toFloat())
                                }
                                else -> {
                                    val w = cropRect.width()
                                    val h = cropRect.height()
                                    val nl = (cropRect.left + dx).coerceIn(0f, screenshot.width - w)
                                    val nt = (cropRect.top + dy).coerceIn(0f, screenshot.height - h)
                                    cropRect.set(nl, nt, nl + w, nt + h)
                                }
                            }
                            lastX = vx
                            lastY = vy
                            invalidate()
                            return true
                        }
                    }
                    return super.onTouchEvent(event)
                }
            }
            addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

            val density = context.resources.displayMetrics.density
            fun d(v: Int) = (v * density).toInt()

            val bar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(d(16), d(12), d(16), d(20))
                gravity = Gravity.CENTER
            }
            val hintBarBg = GradientDrawable().apply {
                setColor(0xDD14141A.toInt())
                cornerRadius = d(28).toFloat()
                setStroke(d(1), 0x44FFFFFF.toInt())
            }
            bar.background = hintBarBg

            val cancelBtn = TextView(context).apply {
                text = "Cancel"
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(d(16), d(10), d(16), d(10))
                setOnClickListener { onCancel() }
            }
            val confirmBtn = TextView(context).apply {
                text = "Isolate & Dress Now"
                setTextColor(Color.WHITE)
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                background = GradientDrawable().apply {
                    setColor(0xFFD8005E.toInt())
                    cornerRadius = d(20).toFloat()
                }
                setPadding(d(18), d(10), d(18), d(10))
                setOnClickListener { onConfirmCrop(RectF(cropRect)) }
            }
            bar.addView(cancelBtn)
            bar.addView(confirmBtn)

            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = d(28)
            }
            addView(bar, lp)
        }
    }

    companion object {
        const val ACTION_START = "com.auradrape.tryon.action.START_OVERLAY"
        const val ACTION_CAPTURE_NOW = "com.auradrape.tryon.action.CAPTURE_NOW"
        const val ACTION_STOP = "com.auradrape.tryon.action.STOP_OVERLAY"
        private const val CHANNEL_ID = "auradrape_overlay_channel"
        private const val NOTIF_ID = 7201
    }
}
