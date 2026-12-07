package com.au.module_androidui.widget

import org.intellij.lang.annotations.Language

/** View 与 Compose 共用的圆角玻璃折射和表面光照。 */
class AndroidTLiquidGlassUtil2 {
    @Language("AGSL")
    val liquidGlassView2 = """
    uniform float2 resolution;
    uniform shader contents;
    uniform int elementsCount;
    uniform float2 glassPositions[10];
    uniform float2 glassSizes[10];
    uniform float glassScales[10];
    uniform float cornerRadii[10];
    uniform float elevations[10];
    uniform float centerDistortions[10];
    uniform float glassTints[40]; // 每个区域依次存放 RGBA
    uniform float glassDarkness[10];
    uniform float glassWarpEdges[10];
    uniform float glassBlurs[10];

    // 圆角矩形的有符号距离和向外法线，圆形使用同一几何计算。
    float3 roundedSurface(float2 local, float2 halfSize, float radius) {
        float2 q = abs(local) - halfSize + radius;
        float2 corner = max(q, 0.0);
        float cornerLength = length(corner);
        float2 normal = cornerLength > 0.0001
            ? corner / cornerLength
            : (q.x > q.y ? float2(1, 0) : float2(0, 1));
        return float3(normal * sign(local), cornerLength + min(max(q.x, q.y), 0.0) - radius);
    }

    float4 sampleContents(float2 p) {
        // RenderEffect 的输入有明确边界，位图输入由 BitmapShader 自身处理边界。
        if (resolution.x > 0.0 && resolution.y > 0.0) {
            p = clamp(p, float2(0.5), resolution - 0.5);
        }
        return contents.eval(p);
    }

    float4 main(float2 fragCoord) {
        float2 samplePos = fragCoord;
        float2 reflectionPos = fragCoord;
        float specular = 0.0;
        float bevelShade = 0.0;
        float dimming = 0.0;
        float shadow = 0.0;
        float blurRadius = 0.0;
        float4 tint = float4(0);
        for (int i = 0; i < 10; i++) {
            if (i >= elementsCount) break;
            float2 halfSize = glassSizes[i] * 0.5;
            float shortRadius = min(halfSize.x, halfSize.y);
            if (shortRadius <= 0.0) continue;
            float radius = clamp(cornerRadii[i], 0.0, shortRadius);
            float2 center = glassPositions[i] + halfSize;
            float2 local = fragCoord - center;
            float3 surface = roundedSurface(local, halfSize, radius);
            float depth = -surface.z;
            if (depth < 0.0) {
                float elevation = elevations[i];
                if (elevation > 0.0) {
                    float distance = roundedSurface(local - float2(0, elevation * 0.5), halfSize, radius).z;
                    shadow = max(shadow, 0.15 * (1.0 - smoothstep(0.0, elevation * 2.0, distance)));
                }
                continue;
            }

            float warp = clamp(glassWarpEdges[i], 0.0, 1.0);
            float bevelWidth = max(1.0, shortRadius * warp * 0.45);
            float slope = 1.0 - smoothstep(0.0, bevelWidth, depth);
            float magnification = 1.0 + max(glassScales[i], 0.0)
                + max(centerDistortions[i], 0.0) * smoothstep(0.0, shortRadius, depth);
            // 平坦区域保留背景细节，靠近轮廓时沿法线弯折，直边不会横向挤压纹理。
            samplePos = center + local / magnification - surface.xy * bevelWidth * warp * slope;

            // 主光来自左上，右下保留较弱的反光。两条亮带均落在轮廓内侧。
            float light = dot(surface.xy, float2(-0.6, -0.8));
            float rimWidth = max(1.0, bevelWidth * 0.24);
            float rim = 1.0 - smoothstep(0.0, rimWidth, depth);
            float glint = rim * (0.07 + 0.69 * pow(max(light, 0.0), 3.0)
                                     + 0.30 * pow(max(-light, 0.0), 4.0));
            if (glint > specular) {
                specular = glint;
                reflectionPos = fragCoord + surface.xy * bevelWidth * 0.7;
            }
            bevelShade = max(bevelShade, slope * (1.0 - rim) * (0.09 - 0.05 * light));
            dimming = max(dimming, glassDarkness[i]);
            blurRadius = max(blurRadius, glassBlurs[i] * 20.0);

            float4 coating = float4(glassTints[i * 4], glassTints[i * 4 + 1],
                                    glassTints[i * 4 + 2], glassTints[i * 4 + 3]);
            tint.rgb = coating.rgb * coating.a + tint.rgb * (1.0 - coating.a);
            tint.a = coating.a + tint.a * (1.0 - coating.a);
        }

        float4 color = sampleContents(samplePos);
        // 仅显式请求模糊的区域执行多点采样，照片上的透明玻璃跳过此分支。
        if (blurRadius > 0.0) {
            float4 sum = float4(0);
            float total = 0.0;
            for (int dx = -5; dx <= 5; dx++) {
                for (int dy = -5; dy <= 5; dy++) {
                    float2 delta = float2(float(dx), float(dy)) * 0.4;
                    float weight = exp(-2.0 * dot(delta, delta));
                    sum += sampleContents(samplePos + delta * blurRadius) * weight;
                    total += weight;
                }
            }
            color = sum / total;
        }
        float luma = dot(color.rgb, float3(0.2126, 0.7152, 0.0722)) / max(color.a, 0.0001);
        // 平滑压低亮背景，保留暗部细节和亮度顺序，让浅色前景保持可读。
        float dim = clamp(dimming, 0.0, 0.99);
        color.rgb /= 1.0 + luma * dim / (1.0 - dim);
        color.rgb = color.rgb * (1.0 - tint.a) + tint.rgb * color.a;
        color.rgb *= (1.0 - bevelShade) * (1.0 - shadow);
        if (specular > 0.0) {
            float4 reflected = sampleContents(reflectionPos);
            float3 lightColor = float3(1) - 0.28 * (reflected.a - reflected.rgb);
            color.rgb = mix(color.rgb, lightColor * color.a, specular);
        }
        return color;
    }
""".trimIndent()
}
