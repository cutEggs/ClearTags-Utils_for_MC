#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform OutlineConfig {
    float Thickness;
    float FillAlpha;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 maxCoord = ivec2(InSize) - ivec2(1);
    ivec2 pixelCoord = clamp(ivec2(floor(texCoord * InSize)), ivec2(0), maxCoord);
    vec4 center = texelFetch(InSampler, pixelCoord, 0);

    // Inside an entity's exact 3D silhouette (wall-piercing because entity_outline has no depth test)
    if (center.a > 0.01) {
        if (FillAlpha > 0.001) {
            // Decode per-entity 3-bit RGB LSB signature: (r&1==0, g&1==1, b&1==0) -> filled
            int rByte = int(floor(center.r * 255.0 + 0.5));
            int gByte = int(floor(center.g * 255.0 + 0.5));
            int bByte = int(floor(center.b * 255.0 + 0.5));
            bool wantsFill = ((rByte & 1) == 0) && ((gByte & 1) == 1) && ((bByte & 1) == 0);
            if (wantsFill) {
                fragColor = vec4(center.rgb, FillAlpha);
                return;
            }
        }
        fragColor = vec4(0.0);
        return;
    }

    // Outside the silhouette: search circular radius = Thickness (1..4 px) for nearest silhouette pixel
    int r = int(Thickness + 0.5);
    float rSq = Thickness * Thickness + 0.25;
    vec3 bestColor = vec3(0.0);
    float bestDistSq = 1e9;
    bool hit = false;

    for (int dy = -4; dy <= 4; dy++) {
        if (abs(dy) > r) continue;
        for (int dx = -4; dx <= 4; dx++) {
            if (abs(dx) > r) continue;
            float dSq = float(dx * dx + dy * dy);
            if (dSq == 0.0 || dSq > rSq) continue;
            vec4 s = texelFetch(InSampler, clamp(pixelCoord + ivec2(dx, dy), ivec2(0), maxCoord), 0);
            if (s.a > 0.01 && dSq < bestDistSq) {
                bestDistSq = dSq;
                bestColor = s.rgb;
                hit = true;
            }
        }
    }

    if (hit) {
        // Pure full-brightness color (no vanilla 0.2 darkening / no black shadow halo)
        fragColor = vec4(bestColor, 1.0);
    } else {
        fragColor = vec4(0.0);
    }
}
