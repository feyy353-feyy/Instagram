package com.example.shader

import androidx.compose.runtime.Immutable

enum class NavTab(val id: String, val index: Int) {
    Home("home", 0),
    Reels("reels", 1),
    Messages("messages", 2),
    Search("search", 3),
    Profile("profile", 4)
}

enum class OverlayInteractionMode(val id: String) {
    PassthroughGlass("passthrough"),
    InteractiveBar("interactive")
}

@Immutable
data class LiquidGlassConfig(
    val presetId: String = GlassPreset.CrystalClear.id,
    val crossWindowBlurPx: Int = 46,
    val refraction: Float = 0.78f,
    val blurRadius: Float = 0.42f,
    val chromaticAberration: Float = 0.76f,
    val specularIntensity: Float = 0.90f,
    val tintAlpha: Float = 0.18f,
    val isSolidComparison: Boolean = false,
    val interactionMode: OverlayInteractionMode = OverlayInteractionMode.InteractiveBar,
    val bottomOffsetDp: Float = 14f,
    val barHeightDp: Float = 62f,
    val horizontalMarginDp: Float = 16f,
    val cornerRadiusPercent: Int = 50,
    val testOverlayEverywhere: Boolean = false,
    val isMasterEnabled: Boolean = false
)

enum class GlassPreset(
    val id: String,
    val label: String,
    val blurPx: Int,
    val refraction: Float,
    val blurRadius: Float,
    val chromatic: Float,
    val specular: Float,
    val tintAlpha: Float
) {
    CrystalClear(
        id = "crystal_clear",
        label = "Crystal",
        blurPx = 46,
        refraction = 0.78f,
        blurRadius = 0.36f,
        chromatic = 0.76f,
        specular = 0.90f,
        tintAlpha = 0.16f
    ),
    ObsidianFrost(
        id = "obsidian_frost",
        label = "Obsidian",
        blurPx = 64,
        refraction = 0.58f,
        blurRadius = 0.65f,
        chromatic = 0.45f,
        specular = 0.75f,
        tintAlpha = 0.42f
    ),
    PrismAqua(
        id = "prism_aqua",
        label = "Prism RGB",
        blurPx = 38,
        refraction = 0.96f,
        blurRadius = 0.24f,
        chromatic = 1.0f,
        specular = 1.0f,
        tintAlpha = 0.12f
    ),
    VelvetSatin(
        id = "velvet_satin",
        label = "Satin",
        blurPx = 76,
        refraction = 0.46f,
        blurRadius = 0.86f,
        chromatic = 0.30f,
        specular = 0.62f,
        tintAlpha = 0.30f
    ),
    UltraClear(
        id = "ultra_clear",
        label = "Ultra Clear",
        blurPx = 28,
        refraction = 0.88f,
        blurRadius = 0.18f,
        chromatic = 0.62f,
        specular = 0.95f,
        tintAlpha = 0.08f
    );

    fun applyTo(base: LiquidGlassConfig): LiquidGlassConfig = base.copy(
        presetId = id,
        crossWindowBlurPx = blurPx,
        refraction = refraction,
        blurRadius = blurRadius,
        chromaticAberration = chromatic,
        specularIntensity = specular,
        tintAlpha = tintAlpha,
        isSolidComparison = false
    )
}
