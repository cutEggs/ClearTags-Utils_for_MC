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
    vec2 oneTexel = 1.0 / InSize;
    vec4 center = texture(InSampler, texCoord);

    // Inside the item's exact 3D silhouette (wall-piercing because entity_outline has no depth test)
    if (center.a > 0.01) {
        if (FillAlpha > 0.001) {
            fragColor = vec4(center.rgb, FillAlpha);
        } else {
            fragColor = vec4(0.0);
        }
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
            vec4 s = texture(InSampler, texCoord + vec2(float(dx), float(dy)) * oneTexel);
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
