package com.auradrape.tryon.service

import android.content.Intent
import android.graphics.Bitmap
import com.auradrape.tryon.domain.GarmentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ScreenSnapBus {
    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private val _projectionReady = MutableStateFlow(false)
    val projectionReady: StateFlow<Boolean> = _projectionReady.asStateFlow()

    private val _garmentVersion = MutableStateFlow(0L)
    val garmentVersion: StateFlow<Long> = _garmentVersion.asStateFlow()

    private val _latestOverlayPreview = MutableStateFlow<Bitmap?>(null)
    val latestOverlayPreview: StateFlow<Bitmap?> = _latestOverlayPreview.asStateFlow()

    private val _overlayStatus = MutableStateFlow("Ready over shopping apps")
    val overlayStatus: StateFlow<String> = _overlayStatus.asStateFlow()

    private val _openTargetTab = MutableStateFlow<String?>(null)
    val openTargetTab: StateFlow<String?> = _openTargetTab.asStateFlow()

    var projectionResultCode: Int = 0
    var projectionResultData: Intent? = null

    fun setOverlayRunning(running: Boolean) {
        _overlayRunning.value = running
    }

    fun setProjectionGrant(resultCode: Int, data: Intent?) {
        projectionResultCode = resultCode
        projectionResultData = data
        _projectionReady.value = data != null
    }

    fun clearProjectionGrant() {
        projectionResultCode = 0
        projectionResultData = null
        _projectionReady.value = false
    }

    fun notifyGarmentCaptured(item: GarmentItem, tryOnPreview: Bitmap?, status: String) {
        _latestOverlayPreview.value = tryOnPreview
        _overlayStatus.value = status
        _garmentVersion.value = System.currentTimeMillis()
    }

    fun updateStatus(text: String) {
        _overlayStatus.value = text
    }

    fun requestOpenTab(tabId: String) {
        _openTargetTab.value = tabId
    }

    fun consumeOpenTab(): String? {
        val t = _openTargetTab.value
        _openTargetTab.value = null
        return t
    }
}
