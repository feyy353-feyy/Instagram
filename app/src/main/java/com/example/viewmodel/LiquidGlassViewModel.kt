package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LiquidGlassPreferences
import com.example.overlay.OverlayPermissionHelper
import com.example.overlay.OverlayStateHub
import com.example.shader.GlassPreset
import com.example.shader.LiquidGlassConfig
import com.example.shader.NavTab
import com.example.shader.OverlayInteractionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioSection(val id: String) {
    Control("control"),
    Shader("shader"),
    Calibrate("calibrate")
}

data class CustomizerUiState(
    val activeSection: StudioSection = StudioSection.Control,
    val config: LiquidGlassConfig = LiquidGlassConfig(),
    val previewTab: NavTab = NavTab.Home,
    val previewBackdropIndex: Int = 0,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val isInstagramInstalled: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isInstagramForeground: Boolean = false
)

class LiquidGlassViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = LiquidGlassPreferences(appContext)

    private val _uiState = MutableStateFlow(CustomizerUiState())
    val uiState: StateFlow<CustomizerUiState> = _uiState.asStateFlow()

    init {
        refreshSystemStatus()

        viewModelScope.launch {
            preferences.configFlow.collect { savedConfig ->
                OverlayStateHub.updateConfig(savedConfig)
                _uiState.update { it.copy(config = savedConfig) }
            }
        }

        viewModelScope.launch {
            OverlayStateHub.isServiceRunning.collect { running ->
                _uiState.update { it.copy(isServiceRunning = running) }
            }
        }

        viewModelScope.launch {
            OverlayStateHub.isInstagramForeground.collect { inFg ->
                _uiState.update { it.copy(isInstagramForeground = inFg) }
            }
        }

        viewModelScope.launch {
            OverlayStateHub.isAccessibilityConnected.collect { connected ->
                _uiState.update {
                    it.copy(
                        hasAccessibilityPermission = connected ||
                            OverlayPermissionHelper.isAccessibilityServiceEnabled(appContext)
                    )
                }
            }
        }
    }

    fun refreshSystemStatus() {
        val canDraw = OverlayPermissionHelper.canDrawOverlays(appContext)
        val hasAcc = OverlayPermissionHelper.isAccessibilityServiceEnabled(appContext)
        val igInstalled = OverlayPermissionHelper.isInstagramInstalled(appContext)
        _uiState.update {
            it.copy(
                hasOverlayPermission = canDraw,
                hasAccessibilityPermission = hasAcc,
                isInstagramInstalled = igInstalled
            )
        }
    }

    fun selectSection(section: StudioSection) {
        _uiState.update { it.copy(activeSection = section) }
    }

    fun selectPreviewTab(tab: NavTab) {
        _uiState.update { it.copy(previewTab = tab) }
    }

    fun cyclePreviewBackdrop() {
        _uiState.update { it.copy(previewBackdropIndex = (it.previewBackdropIndex + 1) % 4) }
    }

    fun setMasterOverlayEnabled(enabled: Boolean): Boolean {
        if (enabled && !OverlayPermissionHelper.canDrawOverlays(appContext)) {
            refreshSystemStatus()
            return false
        }
        val next = _uiState.value.config.copy(
            isMasterEnabled = enabled,
            testOverlayEverywhere = if (!enabled) false else _uiState.value.config.testOverlayEverywhere
        )
        applyAndPersist(next)
        if (enabled) {
            OverlayPermissionHelper.startOverlayService(appContext)
        } else {
            OverlayPermissionHelper.stopOverlayService(appContext)
        }
        return true
    }

    fun setTestOverlayEverywhere(enabled: Boolean): Boolean {
        if (enabled && !OverlayPermissionHelper.canDrawOverlays(appContext)) {
            refreshSystemStatus()
            return false
        }
        val next = _uiState.value.config.copy(
            testOverlayEverywhere = enabled,
            isMasterEnabled = if (enabled) true else _uiState.value.config.isMasterEnabled
        )
        applyAndPersist(next)
        if (enabled || next.isMasterEnabled) {
            OverlayPermissionHelper.startOverlayService(appContext)
        } else {
            OverlayPermissionHelper.stopOverlayService(appContext)
        }
        return true
    }

    fun selectInteractionMode(mode: OverlayInteractionMode) {
        val current = _uiState.value.config
        val adjusted = when (mode) {
            OverlayInteractionMode.PassthroughGlass -> current.copy(
                interactionMode = mode,
                presetId = GlassPreset.ClearSkin.id,
                crossWindowBlurPx = GlassPreset.ClearSkin.blurPx,
                tintAlpha = GlassPreset.ClearSkin.tintAlpha
            )
            OverlayInteractionMode.InteractiveBar -> current.copy(
                interactionMode = mode,
                presetId = GlassPreset.ObsidianGlass.id,
                crossWindowBlurPx = GlassPreset.ObsidianGlass.blurPx,
                tintAlpha = GlassPreset.ObsidianGlass.tintAlpha
            )
        }
        applyAndPersist(adjusted)
    }

    fun selectPreset(preset: GlassPreset) {
        applyAndPersist(preset.applyTo(_uiState.value.config))
    }

    fun updateCrossWindowBlur(blurPx: Int) {
        applyAndPersist(
            _uiState.value.config.copy(
                presetId = "custom",
                crossWindowBlurPx = blurPx.coerceIn(0, 110),
                blurRadius = (blurPx / 110f).coerceIn(0f, 1f)
            )
        )
    }

    fun updateRefraction(value: Float) {
        applyAndPersist(
            _uiState.value.config.copy(presetId = "custom", refraction = value.coerceIn(0f, 1f))
        )
    }

    fun updateChromaticAberration(value: Float) {
        applyAndPersist(
            _uiState.value.config.copy(presetId = "custom", chromaticAberration = value.coerceIn(0f, 1f))
        )
    }

    fun updateSpecularIntensity(value: Float) {
        applyAndPersist(
            _uiState.value.config.copy(presetId = "custom", specularIntensity = value.coerceIn(0f, 1f))
        )
    }

    fun updateTintAlpha(value: Float) {
        applyAndPersist(
            _uiState.value.config.copy(presetId = "custom", tintAlpha = value.coerceIn(0f, 0.95f))
        )
    }

    fun updateAutoAnchor(enabled: Boolean) {
        applyAndPersist(_uiState.value.config.copy(autoAnchorToInstagram = enabled))
    }

    fun updateFineOffsetYDp(dp: Float) {
        applyAndPersist(_uiState.value.config.copy(fineOffsetYDp = dp.coerceIn(-24f, 24f)))
    }

    fun updateEdgeBleedDp(dp: Float) {
        applyAndPersist(_uiState.value.config.copy(edgeBleedDp = dp.coerceIn(0f, 10f)))
    }

    fun updateBottomOffsetDp(dp: Float) {
        applyAndPersist(_uiState.value.config.copy(bottomOffsetDp = dp.coerceIn(0f, 64f)))
    }

    fun updateBarHeightDp(dp: Float) {
        applyAndPersist(_uiState.value.config.copy(barHeightDp = dp.coerceIn(50f, 78f)))
    }

    fun updateHorizontalMarginDp(dp: Float) {
        applyAndPersist(_uiState.value.config.copy(horizontalMarginDp = dp.coerceIn(8f, 36f)))
    }

    fun updateCornerRadiusPercent(percent: Int) {
        applyAndPersist(_uiState.value.config.copy(cornerRadiusPercent = percent.coerceIn(20, 50)))
    }

    fun resetDefaults() {
        val current = _uiState.value.config
        applyAndPersist(
            LiquidGlassConfig(
                isMasterEnabled = current.isMasterEnabled,
                testOverlayEverywhere = current.testOverlayEverywhere
            )
        )
    }

    private fun applyAndPersist(config: LiquidGlassConfig) {
        OverlayStateHub.updateConfig(config)
        _uiState.update { it.copy(config = config) }
        viewModelScope.launch {
            preferences.saveConfig(config)
        }
    }
}
