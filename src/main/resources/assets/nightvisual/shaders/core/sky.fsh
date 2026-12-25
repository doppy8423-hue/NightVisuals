#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec3 skyDir;
in vec3 skyColor;
out vec4 fragColor;

// настройки приходят в стандартном блоке DynamicTransforms
#define COL_A TextureMat[0].rgb
#define TIME TextureMat[0].a
#define COL_B TextureMat[1].rgb
#define BRIGHT TextureMat[2].x
#define SATUR TextureMat[2].y
#define GLOW TextureMat[2].z
#define GRAD TextureMat[2].w
#define STARS TextureMat[3].x
#define STAR_A TextureMat[3].y
#define CLOUD_A TextureMat[3].z
#define AURORA_A TextureMat[3].w
#define COL_C ColorModulator.rgb

#define MOON normalize(vec3(-0.45, 0.55, -0.7))
#define SUN normalize(vec3(0.75, 0.1 + 0.008 * sin(TIME * 0.2), 0.3))

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

vec3 hash3(vec3 p) {
    return vec3(hash(p), hash(p + 19.19), hash(p + 47.77));
}

// один слой звёзд: в каждой ячейке не больше одной
float starLayer(vec3 d, float scale, float amount, float blur) {
    vec3 p = d * scale;
    vec3 cell = floor(p);
    float pick = hash(cell + 5.0);
    if (pick > amount) return 0.0;
    vec3 center = cell + 0.25 + 0.5 * hash3(cell);
    vec3 c = normalize(center);
    float dist = length(d - c) * scale;
    float size = 0.045 + 0.1 * pow(hash(cell + 11.0), 2.0);
    float soft = max(blur, 0.03);
    float core = 1.0 - smoothstep(size - soft * 0.5, size + soft * 0.5, dist);
    // ореол только у крупных звёзд
    float halo = exp(-dist * dist * 22.0) * GLOW * 0.6 * step(0.1, size);
    // мерцание: у каждой звезды своя скорость и фаза
    float twinkle = 0.65 + 0.35 * sin(TIME * (1.5 + 3.0 * hash(cell + 3.0)) + pick * 400.0);
    return (core + halo) * twinkle;
}

vec3 stars(vec3 d, float boost, float blur) {
    float amount = clamp(STARS * boost, 0.0, 1.0);
    float s = starLayer(d, 42.0, amount * 0.28, blur);
    if (s <= 0.0) return vec3(0.0);
    vec3 tint = mix(vec3(1.0), mix(COL_B, COL_C, hash(floor(d * 45.0))), 0.35);
    return tint * s * STAR_A;
}

// сколько звёзд нужно пресету на этой высоте
float starBoost(int preset, vec3 d) {
    if (preset == 1) return 1.2;
    if (preset == 2) return 0.7 * smoothstep(0.3, 0.8, d.y);
    if (preset == 3) return 0.9;
    if (preset == 4) return 0.9;
    float band = exp(-pow(dot(d, normalize(vec3(0.45, 0.55, 0.7))) * 2.2, 2.0));
    return 1.0 + band * 1.4;
}

void main() {
    vec3 d = normalize(skyDir);
    float blur = length(fwidth(d)) * 42.0;
    int preset = int(ModelOffset.x + 0.5);
    int previous = int(ModelOffset.y + 0.5);
    float blend = smoothstep(0.0, 1.0, ModelOffset.z);
    vec3 col = skyColor;

    // какая доля луны и солнца видна во время смены пресета
    float moonPart = (preset == 1 ? blend : 0.0) + (previous == 1 ? 1.0 - blend : 0.0);
    float sunPart = (preset == 2 ? blend : 0.0) + (previous == 2 ? 1.0 - blend : 0.0);
    float disk = 0.0;
    if (moonPart > 0.0) {
        float dist = length(d - MOON);
        if (dist < 0.056) {
            disk = (1.0 - smoothstep(0.052, 0.056, dist)) * moonPart;
            float crater = hash(floor(d * 70.0));
            col = mix(col, mix(vec3(0.95), COL_C, 0.18) * (0.88 + 0.12 * crater), disk);
        }
    }
    if (sunPart > 0.0) {
        float dist = length(d - SUN);
        if (dist < 0.092) {
            vec3 warm = mix(COL_C, vec3(1.0, 0.97, 0.9), 0.45);
            col = mix(col, warm * 1.15, (1.0 - smoothstep(0.085, 0.092, dist)) * sunPart);
        }
    }
    if (STARS > 0.0 && STAR_A > 0.0) {
        float boost = mix(starBoost(previous, d), starBoost(preset, d), blend);
        col += stars(d, boost, blur) * (1.0 - disk);
    }

    // ниже горизонта спокойно гаснет
    col *= 1.0 - 0.55 * smoothstep(0.0, 0.5, -d.y);
    float grey = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(grey), col, SATUR) * BRIGHT;
    // лёгкий шум против полос на градиентах
    col += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0;
    fragColor = vec4(clamp(col, 0.0, 1.0), ColorModulator.a);
}
