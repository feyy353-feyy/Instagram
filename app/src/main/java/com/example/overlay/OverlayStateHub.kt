package com.example.overlay

import android.graphics.PointF
import android.graphics.Rect
import com.example.shader.LiquidGlassConfig
import com.example.shader.NavTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DetectedInstagramBar(
    val boundsInScreen: Rect,
    val tabCenters: Map<NavTab, PointF> = emptyMap(),
    val selectedTab: NavTab? = null
)

/**
 * Process-wide reactive bridge synchronizing MainActivity/ViewModel,
 * LiquidGlassOverlayService, and InstagramDetectorAccessibilityService in real time.
 */
object OverlayStateHub {
    const val INSTAGRAM_PACKAGE = "com.instagram.android"

    private val _config = MutableStateFlow(LiquidGlassConfig())
    val config: StateFlow<LiquidGlassConfig> = _config.asStateFlow()

    private val _isInstagramForeground = MutableStateFlow(false)
    val isInstagramForeground: StateFlow<Boolean> = _isInstagramForeground.asStateFlow()

    private val _detectedBar = MutableStateFlow<DetectedInstagramBar?>(null)
    val detectedBar: StateFlow<DetectedInstagramBar?> = _detectedBar.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _activeTab = MutableStateFlow(NavTab.Home)
    val activeTab: StateFlow<NavTab> = _activeTab.asStateFlow()

    @Volatile
    var onDispatchInstagramTab: ((NavTab, Float, Float) -> Boolean)? = null

    fun updateConfig(newConfig: LiquidGlassConfig) {
        _config.value = newConfig
    }

    fun setInstagramForeground(inForeground: Boolean) {
        _isInstagramForeground.value = inForeground
        if (!inForeground) {
            _detectedBar.value = null
        }
    }

    fun setDetectedBar(bar: DetectedInstagramBar?) {
        _detectedBar.value = bar
        bar?.selectedTab?.let { _activeTab.value = it }
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setActiveTab(tab: NavTab) {
        _activeTab.value = tab
    }
}
