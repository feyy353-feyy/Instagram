package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.shader.GlassPreset
import com.example.shader.LiquidGlassConfig
import com.example.shader.OverlayInteractionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.liquidGlassDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "liquid_glass_customizer_prefs_v2"
)

class LiquidGlassPreferences(private val context: Context) {

    private object Keys {
        val PRESET_ID = stringPreferencesKey("preset_id")
        val CROSS_BLUR_PX = intPreferencesKey("cross_blur_px")
        val REFRACTION = floatPreferencesKey("refraction")
        val BLUR_RADIUS = floatPreferencesKey("blur_radius")
        val CHROMATIC = floatPreferencesKey("chromatic")
        val SPECULAR = floatPreferencesKey("specular")
        val TINT_ALPHA = floatPreferencesKey("tint_alpha")
        val INTERACTION_MODE = stringPreferencesKey("interaction_mode")
        val AUTO_ANCHOR = booleanPreferencesKey("auto_anchor")
        val FINE_OFFSET_Y_DP = floatPreferencesKey("fine_offset_y_dp")
        val EDGE_BLEED_DP = floatPreferencesKey("edge_bleed_dp")
        val BOTTOM_OFFSET_DP = floatPreferencesKey("bottom_offset_dp")
        val BAR_HEIGHT_DP = floatPreferencesKey("bar_height_dp")
        val HORIZONTAL_MARGIN_DP = floatPreferencesKey("horizontal_margin_dp")
        val CORNER_RADIUS_PCT = intPreferencesKey("corner_radius_pct")
        val TEST_EVERYWHERE = booleanPreferencesKey("test_everywhere")
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
    }

    val configFlow: Flow<LiquidGlassConfig> = context.liquidGlassDataStore.data.map { prefs ->
        val default = LiquidGlassConfig()
        val modeId = prefs[Keys.INTERACTION_MODE] ?: default.interactionMode.id
        val interactionMode = OverlayInteractionMode.entries.firstOrNull { it.id == modeId }
            ?: default.interactionMode
        LiquidGlassConfig(
            presetId = prefs[Keys.PRESET_ID] ?: GlassPreset.ObsidianGlass.id,
            crossWindowBlurPx = prefs[Keys.CROSS_BLUR_PX] ?: default.crossWindowBlurPx,
            refraction = prefs[Keys.REFRACTION] ?: default.refraction,
            blurRadius = prefs[Keys.BLUR_RADIUS] ?: default.blurRadius,
            chromaticAberration = prefs[Keys.CHROMATIC] ?: default.chromaticAberration,
            specularIntensity = prefs[Keys.SPECULAR] ?: default.specularIntensity,
            tintAlpha = prefs[Keys.TINT_ALPHA] ?: default.tintAlpha,
            interactionMode = interactionMode,
            autoAnchorToInstagram = prefs[Keys.AUTO_ANCHOR] ?: default.autoAnchorToInstagram,
            fineOffsetYDp = prefs[Keys.FINE_OFFSET_Y_DP] ?: default.fineOffsetYDp,
            edgeBleedDp = prefs[Keys.EDGE_BLEED_DP] ?: default.edgeBleedDp,
            bottomOffsetDp = prefs[Keys.BOTTOM_OFFSET_DP] ?: default.bottomOffsetDp,
            barHeightDp = prefs[Keys.BAR_HEIGHT_DP] ?: default.barHeightDp,
            horizontalMarginDp = prefs[Keys.HORIZONTAL_MARGIN_DP] ?: default.horizontalMarginDp,
            cornerRadiusPercent = prefs[Keys.CORNER_RADIUS_PCT] ?: default.cornerRadiusPercent,
            testOverlayEverywhere = prefs[Keys.TEST_EVERYWHERE] ?: default.testOverlayEverywhere,
            isMasterEnabled = prefs[Keys.MASTER_ENABLED] ?: default.isMasterEnabled
        )
    }

    suspend fun saveConfig(config: LiquidGlassConfig) {
        context.liquidGlassDataStore.edit { prefs ->
            prefs[Keys.PRESET_ID] = config.presetId
            prefs[Keys.CROSS_BLUR_PX] = config.crossWindowBlurPx
            prefs[Keys.REFRACTION] = config.refraction
            prefs[Keys.BLUR_RADIUS] = config.blurRadius
            prefs[Keys.CHROMATIC] = config.chromaticAberration
            prefs[Keys.SPECULAR] = config.specularIntensity
            prefs[Keys.TINT_ALPHA] = config.tintAlpha
            prefs[Keys.INTERACTION_MODE] = config.interactionMode.id
            prefs[Keys.AUTO_ANCHOR] = config.autoAnchorToInstagram
            prefs[Keys.FINE_OFFSET_Y_DP] = config.fineOffsetYDp
            prefs[Keys.EDGE_BLEED_DP] = config.edgeBleedDp
            prefs[Keys.BOTTOM_OFFSET_DP] = config.bottomOffsetDp
            prefs[Keys.BAR_HEIGHT_DP] = config.barHeightDp
            prefs[Keys.HORIZONTAL_MARGIN_DP] = config.horizontalMarginDp
            prefs[Keys.CORNER_RADIUS_PCT] = config.cornerRadiusPercent
            prefs[Keys.TEST_EVERYWHERE] = config.testOverlayEverywhere
            prefs[Keys.MASTER_ENABLED] = config.isMasterEnabled
        }
    }
}
