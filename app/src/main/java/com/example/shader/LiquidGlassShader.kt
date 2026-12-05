package com.example.shader

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/**
 * GPU-accelerated AGSL RuntimeShader engine implementing true real-time
 * Liquid Glass optical refraction, prismatic RGB chromatic aberration,
 * Vogel-disk frosted backdrop blur, interactive convex liquid droplet lensing,
 * and physically-inspired Fresnel specular rim lighting over live Compose content.
 */
object LiquidGlassShader {

    val AGSL_SOURCE: String = """
        uniform shader content;
        uniform float2 resolution;
        uniform float4 barRect;
        uniform float barRadius;
        uniform float4 pillRect;
        uniform float pillRadius;
        uniform float refraction;
        uniform float blurRadius;
        uniform float chromatic;
        uniform float specular;
        uniform float tintAlpha;
        uniform float dropletBoost;
        uniform float time;
        uniform float solidMode;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float2 gradRoundedBox(float2 p, float2 b, float r) {
            float eps = 1.5;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        half3 sampleClamped(float2 coord) {
            float2 c = clamp(coord, float2(1.0), max(resolution - float2(1.0), float2(2.0)));
            return content.eval(c).rgb;
        }

        half3 sampleVogelBlur(float2 center, float radiusPx) {
            if (radiusPx < 0.4) {
                return sampleClamped(center);
            }
            half3 acc = sampleClamped(center) * half(1.35);
            float weightSum = 1.35;
            const float goldenAngle = 2.39996323;
            for (int i = 1; i <= 12; i++) {
                float fi = float(i);
                float r = sqrt(fi / 12.0) * radiusPx;
                float theta = fi * goldenAngle;
                float2 offset = float2(cos(theta), sin(theta)) * r;
                float w = 1.0 - (fi / 15.0);
                acc += sampleClamped(center + offset) * half(w);
                weightSum += w;
            }
            return acc / half(weightSum);
        }

        half3 boostVibrance(half3 col, float amount) {
            half luma = dot(col, half3(0.299, 0.587, 0.114));
            return clamp(mix(half3(luma), col, half(1.0 + amount)), half3(0.0), half3(1.0));
        }

        half4 main(float2 fragCoord) {
            float barW = barRect.z - barRect.x;
            float barH = barRect.w - barRect.y;
            if (barW <= 2.0 || barH <= 2.0) {
                return content.eval(fragCoord);
            }

            float2 barCenter = float2((barRect.x + barRect.z) * 0.5, (barRect.y + barRect.w) * 0.5);
            float2 barHalf = float2(barW * 0.5, barH * 0.5);
            float2 pBar = fragCoord - barCenter;
            float dBar = sdRoundedBox(pBar, barHalf, barRadius);

            // Fast path: untouched crisp pixels outside glass bar + ambient shadow
            if (dBar > 18.0) {
                return content.eval(fragCoord);
            }

            half4 basePixel = content.eval(fragCoord);

            // Soft floating drop shadow & subtle caustic halo just outside capsule
            if (dBar > 0.75) {
                float shadowT = exp(-dBar * 0.22);
                float downBias = smoothstep(-barHalf.y, barHalf.y, pBar.y);
                float shadowAmt = shadowT * mix(0.22, 0.44, downBias);
                half3 shadowed = basePixel.rgb * half(1.0 - shadowAmt);
                return half4(shadowed, basePixel.a);
            }

            // Inner active liquid droplet coordinates
            float pillW = pillRect.z - pillRect.x;
            float pillH = pillRect.w - pillRect.y;
            float2 pillCenter = float2((pillRect.x + pillRect.z) * 0.5, (pillRect.y + pillRect.w) * 0.5);
            float2 pillHalf = float2(max(pillW * 0.5, 1.0), max(pillH * 0.5, 1.0));
            float2 pPill = fragCoord - pillCenter;
            float dPill = sdRoundedBox(pPill, pillHalf, pillRadius);
            float insidePill = 1.0 - smoothstep(-1.2, 1.2, dPill);

            // Instant Before/After comparison mode (flat opaque dark pill like original screenshot)
            if (solidMode > 0.5) {
                half3 solidBarCol = half3(0.110, 0.118, 0.129);
                half3 solidPillCol = half3(0.180, 0.192, 0.216);
                half3 finalSolid = mix(solidBarCol, solidPillCol, half(insidePill));
                float aaSolid = 1.0 - smoothstep(-0.75, 0.75, dBar);
                return half4(mix(basePixel.rgb, finalSolid, half(aaSolid)), basePixel.a);
            }

            // Outer capsule bevel normal & optical lens curve
            float2 nBar = gradRoundedBox(pBar, barHalf, barRadius);
            float edgeDepth = max(-dBar, 0.0);
            float bevelWidth = max(barRadius * 0.92, 26.0);
            float bevelT = 1.0 - clamp(edgeDepth / bevelWidth, 0.0, 1.0);
            float lensCurve = bevelT * bevelT * (3.0 - 2.0 * bevelT);

            // Subtle convex dome magnification across the bar + strong rim bending
            float2 domeShift = float2(pBar.x * -0.018, pBar.y * -0.065) * refraction;
            float2 barRefract = -nBar * (lensCurve * refraction * 34.0) + domeShift;

            // Active droplet convex water-lens distortion
            float2 nPill = gradRoundedBox(pPill, pillHalf, pillRadius);
            float pillDepth = max(-dPill, 0.0);
            float pillBevelW = max(pillRadius * 0.85, 16.0);
            float pillBevelT = (1.0 - clamp(pillDepth / pillBevelW, 0.0, 1.0)) * insidePill;
            float pillLensCurve = pillBevelT * pillBevelT;

            float2 dropletRefract = (
                -nPill * (pillLensCurve * (14.0 + 18.0 * dropletBoost) * max(refraction, 0.35)) +
                (pPill * (-0.085 - 0.08 * dropletBoost))
            ) * insidePill;

            float2 sampleOrigin = fragCoord + barRefract + dropletRefract;

            // Adaptive frosted backdrop blur (slightly clearer inside the active crystal droplet)
            float effectiveBlur = blurRadius * 17.5 * mix(1.0, 0.58, insidePill);
            half3 frosted = sampleVogelBlur(sampleOrigin, effectiveBlur);

            // Chromatic dispersion (prismatic RGB wavelength split near curved glass rims)
            float prismFactor = clamp(lensCurve * 1.15 + pillLensCurve * 0.95, 0.0, 1.4);
            if (chromatic > 0.01 && prismFactor > 0.02) {
                float2 prismVec = (nBar * lensCurve * 11.5 + nPill * pillLensCurve * (8.0 + 5.0 * dropletBoost)) * chromatic;
                half rChan = sampleClamped(sampleOrigin + prismVec).r;
                half bChan = sampleClamped(sampleOrigin - prismVec).b;
                float dispMix = clamp(prismFactor * chromatic * 0.82, 0.0, 0.9);
                frosted.r = mix(frosted.r, rChan, half(dispMix));
                frosted.b = mix(frosted.b, bChan, half(dispMix));
            }

            // Enrich transmitted light so underlying feed colors glow luminously through glass
            half3 glassColor = boostVibrance(frosted, 0.22);

            // Translucent dark-crystal glass body tint
            half3 obsidianTint = half3(0.06, 0.07, 0.10);
            glassColor = mix(glassColor, obsidianTint, half(clamp(tintAlpha, 0.0, 0.85)));

            // Bright cool-white translucent sheen inside the active liquid droplet
            float dropletSheen = (0.11 + 0.09 * dropletBoost) * insidePill;
            glassColor = mix(glassColor, half3(0.92, 0.96, 1.0), half(dropletSheen));

            // Top directional specular rim & Fresnel grazing highlight
            float2 topLight = normalize(float2(-0.28, -0.96));
            float2 botLight = normalize(float2(0.24, 0.97));
            float topSpec = pow(max(dot(nBar, topLight), 0.0001), 2.2);
            float botSpec = pow(max(dot(nBar, botLight), 0.0001), 3.0) * 0.45;
            float shimmer = 0.85 + 0.15 * sin(pBar.x * 0.016 - time * 1.5);

            float outerRim = 1.0 - smoothstep(0.0, 2.8, edgeDepth);
            float innerGlow = (1.0 - smoothstep(0.0, 14.0, edgeDepth)) * 0.22;
            float fresnel = (outerRim * (0.42 + 0.78 * topSpec + botSpec) + innerGlow * (0.5 + 0.6 * topSpec)) * specular * shimmer;

            // Prismatic iridescent tint along the rim when chromatic aberration is active
            half3 rimTint = mix(
                half3(0.96, 0.98, 1.0),
                half3(
                    0.82 + 0.18 * sin(pBar.x * 0.025 + time),
                    0.90 + 0.10 * sin(pBar.x * 0.025 + time + 2.1),
                    1.0
                ),
                half(chromatic * 0.55)
            );
            glassColor += rimTint * half(fresnel * 0.88);

            // Active droplet crisp crystal outline & top caustic highlight
            float pillRim = (1.0 - smoothstep(0.0, 2.4, pillDepth)) * insidePill;
            float pillTopSpec = pow(max(dot(nPill, topLight), 0.0001), 2.0);
            float pillHighlight = pillRim * (0.35 + 0.72 * pillTopSpec) * (0.65 + 0.45 * dropletBoost) * max(specular, 0.35);
            glassColor += half3(0.95, 0.98, 1.0) * half(pillHighlight * 0.75);

            // Subtle upper glass meniscus sheen across top 35% of the pill
            float topMeniscus = (1.0 - smoothstep(-max(barHalf.y, 1.0), 0.1, pBar.y)) *
                (1.0 - smoothstep(0.0, max(barHalf.y, 1.0), abs(pBar.y)));
            glassColor += half3(0.85, 0.92, 1.0) * half(topMeniscus * 0.08 * specular);

            // Anti-aliased capsule edge blend
            float aaEdge = 1.0 - smoothstep(-0.75, 0.75, dBar);
            half3 finalRgb = mix(basePixel.rgb, clamp(glassColor, half3(0.0), half3(1.0)), half(aaEdge));
            return half4(finalRgb, basePixel.a);
        }
    """.trimIndent()

    val isAgslSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createRuntimeShader(): RuntimeShader = RuntimeShader(AGSL_SOURCE)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun updateAndBuildNativeRenderEffect(
        shader: RuntimeShader,
        viewportWidth: Float,
        viewportHeight: Float,
        barRect: Rect,
        barCornerRadiusPx: Float,
        pillRect: Rect,
        pillCornerRadiusPx: Float,
        config: LiquidGlassConfig,
        dropletBoost: Float,
        timeSeconds: Float
    ): RenderEffect {
        shader.setFloatUniform("resolution", viewportWidth.coerceAtLeast(1f), viewportHeight.coerceAtLeast(1f))
        shader.setFloatUniform("barRect", barRect.left, barRect.top, barRect.right, barRect.bottom)
        shader.setFloatUniform("barRadius", barCornerRadiusPx)
        shader.setFloatUniform("pillRect", pillRect.left, pillRect.top, pillRect.right, pillRect.bottom)
        shader.setFloatUniform("pillRadius", pillCornerRadiusPx)
        shader.setFloatUniform("refraction", config.refraction)
        shader.setFloatUniform("blurRadius", config.blurRadius)
        shader.setFloatUniform("chromatic", config.chromaticAberration)
        shader.setFloatUniform("specular", config.specularIntensity)
        shader.setFloatUniform("tintAlpha", config.tintAlpha)
        shader.setFloatUniform("dropletBoost", dropletBoost)
        shader.setFloatUniform("time", timeSeconds)
        shader.setFloatUniform("solidMode", if (config.isSolidComparison) 1f else 0f)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun updateAndBuildRenderEffect(
        shader: RuntimeShader,
        viewportWidth: Float,
        viewportHeight: Float,
        barRect: Rect,
        barCornerRadiusPx: Float,
        pillRect: Rect,
        pillCornerRadiusPx: Float,
        config: LiquidGlassConfig,
        dropletBoost: Float,
        timeSeconds: Float
    ): ComposeRenderEffect {
        return updateAndBuildNativeRenderEffect(
            shader = shader,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            barRect = barRect,
            barCornerRadiusPx = barCornerRadiusPx,
            pillRect = pillRect,
            pillCornerRadiusPx = pillCornerRadiusPx,
            config = config,
            dropletBoost = dropletBoost,
            timeSeconds = timeSeconds
        ).asComposeRenderEffect()
    }
}
