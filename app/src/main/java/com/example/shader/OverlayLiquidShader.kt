package com.example.shader

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Self-contained AGSL RuntimeShader designed for translucent Android System Overlay windows
 * layered directly over the official Instagram app's bottom navigation bar.
 *
 * Supports both:
 *  - Full Clean Replacement mode (high frosted obsidian glass density + high cross-window blur
 *    so Instagram's underlying flat icons completely disappear with zero ghosting/double icons,
 *    while ambient feed light, prismatic Fresnel rims, and convex droplet refraction shine).
 *  - Passthrough Glass Skin mode (ultra-clear optical bevel & prismatic gloss over native IG icons).
 */
object OverlayLiquidShader {

    val AGSL_SOURCE: String = """
        uniform float2 resolution;
        uniform float barRadius;
        uniform float4 pillRect;
        uniform float pillRadius;
        uniform float refraction;
        uniform float chromatic;
        uniform float specular;
        uniform float tintAlpha;
        uniform float dropletBoost;
        uniform float showDroplet;
        uniform float time;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float2 gradRoundedBox(float2 p, float2 b, float r) {
            float eps = 1.4;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        half4 main(float2 fragCoord) {
            float2 center = resolution * 0.5;
            float2 halfSize = max(center - float2(1.0), float2(2.0));
            float r = min(barRadius, min(halfSize.x, halfSize.y));
            float2 p = fragCoord - center;
            float d = sdRoundedBox(p, halfSize, r);

            float aa = 1.0 - smoothstep(-1.0, 1.0, d);
            if (aa <= 0.001) {
                return half4(0.0);
            }

            float2 n = gradRoundedBox(p, halfSize, r);
            float edgeDepth = max(-d, 0.0);
            float bevelW = max(r * 0.85, 22.0);
            float bevelT = 1.0 - clamp(edgeDepth / bevelW, 0.0, 1.0);
            float lensCurve = bevelT * bevelT * (3.0 - 2.0 * bevelT);

            // Rich deep-crystal obsidian gradient base; high tintAlpha cleanly erases underlying IG icons
            float verticalGrad = clamp((p.y / max(halfSize.y, 1.0)) * 0.5 + 0.5, 0.0, 1.0);
            half3 topTint = half3(0.095, 0.112, 0.155);
            half3 botTint = half3(0.045, 0.055, 0.082);
            half3 baseTint = mix(topTint, botTint, half(verticalGrad));

            float baseAlpha = clamp(tintAlpha * 0.96 + lensCurve * 0.14 * refraction, 0.06, 0.95);

            // Directional studio light + animated liquid caustic sweep
            float2 topLight = normalize(float2(-0.26, -0.96));
            float2 botLight = normalize(float2(0.24, 0.97));
            float topSpec = pow(max(dot(n, topLight), 0.0001), 2.1);
            float botSpec = pow(max(dot(n, botLight), 0.0001), 2.8) * 0.52;
            float sweep = 0.82 + 0.18 * sin(p.x * 0.015 - time * 1.6);

            // Crisp Fresnel rim + curved glass bevel internal reflection
            float outerRim = 1.0 - smoothstep(0.0, 2.8, edgeDepth);
            float innerBevel = (1.0 - smoothstep(0.0, 16.0, edgeDepth)) * 0.36;
            float fresnel = (outerRim * (0.50 + 0.82 * topSpec + botSpec) + innerBevel * (0.46 + 0.65 * topSpec)) * specular * sweep;

            // Prismatic chromatic dispersion along the curved bevel edge
            float phase = p.x * 0.022 + p.y * 0.035 - time * 0.9;
            half3 prismCol = half3(
                0.62 + 0.38 * sin(phase),
                0.76 + 0.24 * sin(phase + 2.094),
                0.84 + 0.16 * sin(phase + 4.188)
            );
            half3 rimCol = mix(half3(0.95, 0.98, 1.0), prismCol, half(chromatic * 0.72));

            // Soft upper liquid meniscus sheen across top curve
            float meniscus = (1.0 - smoothstep(-halfSize.y, 2.0, p.y)) *
                (1.0 - smoothstep(0.0, halfSize.y, abs(p.y))) * 0.18 * specular;

            half3 rgb = baseTint + rimCol * half(fresnel * 0.96) + half3(0.86, 0.94, 1.0) * half(meniscus);
            float alpha = clamp(baseAlpha + fresnel * 0.58 + meniscus * 0.35, 0.0, 0.98);

            // Interactive convex liquid droplet lens around active tab
            if (showDroplet > 0.5 && (pillRect.z - pillRect.x) > 4.0) {
                float2 pillCenter = float2((pillRect.x + pillRect.z) * 0.5, (pillRect.y + pillRect.w) * 0.5);
                float2 pillHalf = float2(max((pillRect.z - pillRect.x) * 0.5, 1.0), max((pillRect.w - pillRect.y) * 0.5, 1.0));
                float2 pPill = fragCoord - pillCenter;
                float dPill = sdRoundedBox(pPill, pillHalf, pillRadius);
                float insidePill = 1.0 - smoothstep(-1.2, 1.2, dPill);
                if (insidePill > 0.001) {
                    float2 nPill = gradRoundedBox(pPill, pillHalf, pillRadius);
                    float pillDepth = max(-dPill, 0.0);
                    float pillRim = (1.0 - smoothstep(0.0, 2.5, pillDepth)) * insidePill;
                    float pillTop = pow(max(dot(nPill, topLight), 0.0001), 1.9);
                    float dropletGlow = pillRim * (0.44 + 0.76 * pillTop) * (0.75 + 0.4 * dropletBoost) * max(specular, 0.4);
                    float bodyFill = (0.16 + 0.12 * dropletBoost) * insidePill;
                    half3 dropletTint = mix(half3(0.92, 0.97, 1.0), prismCol, half(chromatic * 0.35));
                    rgb = mix(rgb, dropletTint, half(bodyFill)) + half3(0.96, 0.99, 1.0) * half(dropletGlow * 0.85);
                    alpha = clamp(alpha + bodyFill * 0.35 + dropletGlow * 0.45, 0.0, 0.99);
                }
            }

            float finalA = alpha * aa;
            half3 premul = clamp(rgb, half3(0.0), half3(1.0)) * half(finalA);
            return half4(premul, half(finalA));
        }
    """.trimIndent()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShader(): RuntimeShader = RuntimeShader(AGSL_SOURCE)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun updateAndBuildBrush(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        barCornerRadiusPx: Float,
        pillRect: Rect,
        pillCornerRadiusPx: Float,
        config: LiquidGlassConfig,
        dropletBoost: Float,
        showDroplet: Boolean,
        timeSeconds: Float
    ): ShaderBrush {
        shader.setFloatUniform("resolution", width.coerceAtLeast(2f), height.coerceAtLeast(2f))
        shader.setFloatUniform("barRadius", barCornerRadiusPx)
        shader.setFloatUniform("pillRect", pillRect.left, pillRect.top, pillRect.right, pillRect.bottom)
        shader.setFloatUniform("pillRadius", pillCornerRadiusPx)
        shader.setFloatUniform("refraction", config.refraction)
        shader.setFloatUniform("chromatic", config.chromaticAberration)
        shader.setFloatUniform("specular", config.specularIntensity)
        shader.setFloatUniform("tintAlpha", config.tintAlpha)
        shader.setFloatUniform("dropletBoost", dropletBoost)
        shader.setFloatUniform("showDroplet", if (showDroplet) 1f else 0f)
        shader.setFloatUniform("time", timeSeconds)
        return ShaderBrush(shader)
    }
}
