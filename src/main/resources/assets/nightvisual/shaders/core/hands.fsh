#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D DepthSampler;
out vec4 fragColor;

#define COL_B TextureMat[0].rgb
#define TIME TextureMat[0].a
#define GLOW TextureMat[1].x
#define POWER TextureMat[1].y
#define LINE TextureMat[1].z
#define FILL TextureMat[1].w
#define PULSE TextureMat[2].x

bool hand(ivec2 p, ivec2 size) {
    return texelFetch(DepthSampler, clamp(p, ivec2(0), size - 1), 0).r < 0.99999;
}

void main() {
    ivec2 size = textureSize(DepthSampler, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    // толщина задана для экрана высотой 768 и растёт вместе с ним
    float scale = float(size.y) / 768.0;
    float wave = 0.5 + 0.5 * sin((gl_FragCoord.x + gl_FragCoord.y) / (90.0 * scale) - TIME * 2.0);
    vec3 color = mix(ColorModulator.rgb, COL_B, wave);
    float pulse = PULSE > 0.5 ? 0.7 + 0.3 * sin(TIME * 3.0) : 1.0;

    if (hand(p, size)) {
        if (FILL <= 0.0) discard;
        fragColor = vec4(color, FILL * pulse);
        return;
    }

    float alpha = 0.0;
    if (LINE > 0.0) {
        float w = max(1.0, LINE * scale);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.7853982;
            if (hand(p + ivec2(round(vec2(cos(a), sin(a)) * w)), size)) {
                alpha = 1.0;
                break;
            }
        }
    }
    if (alpha < 1.0 && GLOW > 0.0) {
        float radius = GLOW * scale;
        // 12 направлений по 4 шага; небольшой поворот по пикселям убирает полосы
        float turn = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) * 0.5236;
        float near = 1.0;
        for (int i = 0; i < 12; i++) {
            float a = float(i) * 0.5235988 + turn;
            vec2 dir = vec2(cos(a), sin(a));
            for (int s = 1; s <= 4; s++) {
                float k = float(s) / 4.0;
                if (k >= near) break;
                if (hand(p + ivec2(round(dir * radius * k)), size)) {
                    near = k;
                    break;
                }
            }
        }
        float soft = 1.0 - near * 0.8;
        if (near < 1.0) alpha = max(alpha, clamp(soft * soft * POWER, 0.0, 1.0));
    }
    if (alpha <= 0.003) discard;
    fragColor = vec4(mix(color, vec3(1.0), alpha * alpha * 0.25), alpha * pulse);
}
