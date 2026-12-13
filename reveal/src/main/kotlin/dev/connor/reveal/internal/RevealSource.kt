package dev.connor.reveal.internal

// Adapted from Yyilin001's ProgressiveDither.metal (MIT, see LICENSE).
// AGSL layout(color) uniforms are straight RGBA. Child samples and output are premultiplied.
internal const val RevealSource = """
uniform shader content;
uniform float2 extent;
uniform float pixelsPerDp;
uniform float progress;
uniform float scale;
uniform int mode;
uniform int colorOnly;
uniform float2 axis;
uniform float lineOpacity;
layout(color) uniform half4 ink;
layout(color) uniform half4 paper;

float luminance(float3 rgb) {
    return dot(rgb, float3(0.299, 0.587, 0.114));
}

float tone(float y) {
    return pow(clamp((y - 0.04) / 0.86, 0.0, 1.0), 0.85);
}

float bayer(float2 cell) {
    float rank = 0.0;
    for (int i = 0; i < 3; ++i) {
        float2 bits = mod(cell, 2.0);
        rank = rank * 4.0 + abs(bits.x - bits.y) * 2.0 + bits.y;
        cell = floor(cell * 0.5);
    }
    return (rank + 0.5) / 64.0;
}

float cellOrder(float2 cell, float seed) {
    float2 tile = floor(cell / 8.0) + seed * float2(17.0, 31.0);
    float jitter = fract(sin(dot(tile, float2(127.1, 311.7))) * 43758.5453123);
    return fract(bayer(cell) + jitter);
}

float4 blockColor(float2 cell, float side) {
    float2 hi = max(extent - 0.5, float2(0.5));
    float2 a = clamp((cell + 0.25) * side, float2(0.5), hi);
    float2 b = clamp((cell + 0.75) * side, float2(0.5), hi);
    float4 sum = float4(content.eval(a)) + float4(content.eval(b))
        + float4(content.eval(float2(a.x, b.y))) + float4(content.eval(float2(b.x, a.y)));
    return float4(clamp(sum.rgb / max(sum.a, 0.004), 0.0, 1.0), sum.a * 0.25);
}

float4 premultiplied(float4 straight) {
    return float4(straight.rgb * straight.a, straight.a);
}

float sideFor(int stage) {
    float base = max(8.0, floor(32.0 * scale + 0.5));
    float factor = stage == 0 ? 1.0 : (stage < (colorOnly == 1 ? 2 : 3) ? 2.0 : 4.0);
    return max(1.0, extent.x / (base * factor));
}

half4 renderStage(float2 pos, int stage, float4 low, float4 high) {
    if (stage < 0) return half4(premultiplied(float4(paper)) * content.eval(pos).a);
    if (stage >= (colorOnly == 1 ? 3 : 5)) return content.eval(pos);

    float side = sideFor(stage);
    float2 cell = floor(pos / side);
    float4 src = blockColor(cell, side);
    if (src.a <= 0.001) return half4(0.0);
    float t = bayer(cell);
    if (colorOnly == 1) {
        float levels = stage == 0 ? 5.0 : (stage == 1 ? 7.0 : 10.0);
        float weight = stage == 0 ? 0.45 : (stage == 1 ? 0.65 : 0.80);
        float3 quantized = floor(src.rgb * levels + t) / levels;
        return half4(mix(quantized, src.rgb, weight) * src.a, src.a);
    }

    float y = luminance(src.rgb);
    if (stage <= 2) {
        float q = stage < 2 ? step(t, tone(y)) : floor(tone(y) * 3.0 + t) / 3.0;
        return half4(mix(premultiplied(low), premultiplied(high), q) * src.a);
    }
    if (stage == 3) {
        float q = floor(y * 3.0 + t) / 3.0;
        float3 chroma = src.rgb - y;
        float sat = mix(0.65, 1.05, smoothstep(0.08, 0.35, length(chroma)));
        float3 tint = clamp(float3(q) + chroma * sat, 0.0, 1.0);
        tint = mix(tint, high.rgb, smoothstep(0.92, 1.0, q) * paper.a * 0.38);
        tint = mix(tint, low.rgb, (1.0 - smoothstep(0.0, 0.08, q)) * 0.38);
        return half4(tint * src.a, src.a);
    }
    float3 offsets = float3(t, bayer(cell + float2(2, 0)), bayer(cell + float2(0, 2)));
    float3 rgb = mix(floor(src.rgb * 4.0 + offsets) * 0.25, src.rgb, 0.25);
    return half4(rgb * src.a, src.a);
}

half4 bloom(float2 pos, float4 low, float4 high) {
    float p = progress;
    float cols = mix(32.0, 156.0, pow(smoothstep(0.0, 1.0, p), 1.25)) * scale;
    float side = max(1.0, extent.x / max(cols, 8.0));
    float2 cell = floor(pos / side);
    float4 src = blockColor(cell, side);
    float y = luminance(src.rgb);
    float start = cellOrder(cell, 3.0) * 0.42;
    float growth = smoothstep(start, start + 0.34, p);
    float radius = colorOnly == 1
        ? mix(0.68, 1.02, smoothstep(0.18, 0.65, p))
        : mix(clamp((1.0 - y) * 1.05 + 0.12, 0.15, 0.95), 1.02, smoothstep(0.28, 0.72, p));
    float2 uv = abs(fract(pos / side) - 0.5) * 2.0;
    float dist = mix(length(uv), max(uv.x, uv.y), smoothstep(0.15, 0.65, p));
    float edge = growth * radius;
    float mask = growth == 0.0 ? 0.0 : 1.0 - smoothstep(edge - 0.08, edge + 0.02, dist);
    float t = bayer(cell);
    float4 tile;
    if (colorOnly == 1) {
        float3 rgb = mix(floor(src.rgb * 6.0 + t) / 6.0, src.rgb, smoothstep(0.15, 0.78, p));
        tile = float4(rgb, 1.0);
    } else {
        float mono = step(t, tone(y));
        float gray = floor(y * 4.0 + t) * 0.25;
        float shade = mix(mono, gray, smoothstep(0.18, 0.40, p));
        tile = mix(premultiplied(low), premultiplied(high), shade);
        float3 quantized = floor(src.rgb * 4.0 + t) * 0.25;
        tile = mix(tile, float4(quantized, 1.0), smoothstep(0.38, 0.65, p));
        tile = mix(tile, float4(src.rgb, 1.0), smoothstep(0.62, 0.90, p));
    }
    half4 art = half4(mix(premultiplied(float4(paper)), tile, mask) * src.a);
    if (p <= 0.84) return art;
    return mix(art, content.eval(pos), half(smoothstep(0.84, 1.0, p)));
}

half4 scan(float2 pos, float4 low, float4 high, bool dark) {
    float passes = progress * (colorOnly == 1 ? 3.0 : 5.0);
    float sweep = fract(passes);
    float coord = dot(pos / extent - 0.5, axis) + 0.5;
    int stage = int(floor(passes)) + (coord < sweep ? 1 : 0);
    half4 result = renderStage(pos, stage, low, high);
    if (lineOpacity > 0.001 && sweep > 0.002 && sweep < 0.998) {
        float d = abs(coord - sweep) * dot(extent, abs(axis)) / pixelsPerDp;
        float line = (1.0 - smoothstep(0.25, 1.75, d)) * lineOpacity;
        half3 gleam = dark ? half3(0.92, 0.91, 0.89) : half3(1.0, 0.99, 0.97);
        result.rgb = mix(result.rgb, gleam * result.a, half(line));
    }
    return result;
}

half4 main(float2 pos) {
    bool dark = paper.a > 0.05 && luminance(ink.rgb) > luminance(paper.rgb);
    float4 low = float4(dark ? paper : ink);
    float4 high = float4(dark ? ink : paper);
    if (mode == 2) return bloom(pos, low, high);
    if (mode == 3) return scan(pos, low, high, dark);

    float phases = progress * (colorOnly == 1 ? 4.0 : 6.0);
    int stage = int(floor(phases));
    float fraction = fract(phases);
    float side = sideFor(stage);
    float2 cell = floor(pos / side);
    if (mode == 1) {
        float2 center = (cell + 0.5) * side;
        float distanceRatio = min(length(center * 2.0 - extent) / length(extent), 1.0);
        fraction = clamp((fraction * 1.28 - distanceRatio) / 0.28, 0.0, 1.0);
    }
    float threshold = cellOrder(cell, float(stage) + (mode == 1 ? 7.0 : 1.0));
    return renderStage(pos, fraction > threshold ? stage : stage - 1, low, high);
}
"""
