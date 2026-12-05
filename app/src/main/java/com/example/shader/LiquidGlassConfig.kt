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
    val presetId: String = GlassPreset.ObsidianGlass.id,
    val crossWindowBlurPx: Int = 88,
    val refraction: Float = 0.80f,
    val blurRadius: Float = 0.72f,
    val chromaticAberration: Float = 0.78f,
    val specularIntensity: Float = 0.92f,
    val tintAlpha: Float = 0.78f,
    val isSolidComparison: Boolean = false,
    val interactionMode: OverlayInteractionMode = OverlayInteractionMode.InteractiveBar,
    val autoAnchorToInstagram: Boolean = true,
    val fineOffsetYDp: Float = 0f,
    val edgeBleedDp: Float = 4f,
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
    ObsidianGlass(
        id = "obsidian_glass",
        label = "Obsidian Cover",
        blurPx = 88,
        refraction = 0.80f,
        blurRadius = 0.72f,
        chromatic = 0.78f,
        specular = 0.92f,
        tintAlpha = 0.78f
    ),
    PrismLiquid(
        id = "prism_liquid",
        label = "Prism RGB",
        blurPx = 92,
        refraction = 0.96f,
        blurRadius = 0.68f,
        chromatic = 1.0f,
        specular = 1.0f,
        tintAlpha = 0.74f
    ),
    CrystalFrost(
        id = "crystal_frost",
        label = "Crystal Frost",
        blurPx = 96,
        refraction = 0.74f,
        blurRadius = 0.84f,
        chromatic = 0.62f,
        specular = 0.88f,
        tintAlpha = 0.68f
    ),
    MidnightSatin(
        id = "midnight_satin",
        label = "Velvet Dark",
        blurPx = 100,
        refraction = 0.56f,
        blurRadius = 0.92f,
        chromatic = 0.35f,
        specular = 0.70f,
        tintAlpha = 0.86f
    ),
    ClearSkin(
        id = "clear_skin",
        label = "Clear Skin",
        blurPx = 28,
        refraction = 0.86f,
        blurRadius = 0.24f,
        chromatic = 0.75f,
        specular = 0.95f,
        tintAlpha = 0.16f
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
