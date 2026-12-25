#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec3 skyDir;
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

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

vec3 hash3(vec3 p) {
    return vec3(hash(p), hash(p + 19.19), hash(p + 47.77));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += amp * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amp *= 0.5;
    }
    return sum;
}

// один слой звёзд: в каждой ячейке не больше одной
float starLayer(vec3 d, float scale, float amount) {
    vec3 p = d * scale;
    vec3 cell = floor(p);
    float pick = hash(cell + 5.0);
    if (pick > amount) return 0.0;
    vec3 center = cell + 0.25 + 0.5 * hash3(cell);
    vec3 c = normalize(center);
    float dist = length(d - c) * scale;
    float size = 0.045 + 0.1 * pow(hash(cell + 11.0), 2.0);
    float soft = max(length(fwidth(p)), 0.03);
    float core = 1.0 - smoothstep(size - soft * 0.5, size + soft * 0.5, dist);
    // ореол только у крупных звёзд
    float halo = exp(-dist * dist * 22.0) * GLOW * 0.6 * step(0.1, size);
    // мерцание: у каждой звезды своя скорость и фаза
    float twinkle = 0.65 + 0.35 * sin(TIME * (1.5 + 3.0 * hash(cell + 3.0)) + pick * 400.0);
    return (core + halo) * twinkle;
}

vec3 stars(vec3 d, float boost) {
    float amount = clamp(STARS * boost, 0.0, 1.0);
    float s = starLayer(d, 38.0, amount * 0.22) + starLayer(d, 90.0, amount * 0.07) * 0.6;
    vec3 tint = mix(vec3(1.0), mix(COL_B, COL_C, hash(floor(d * 45.0))), 0.35);
    return tint * s * STAR_A;
}

// ---------- пресеты ----------

vec3 horizonColor(int preset) {
    if (preset == 1) return COL_B * 0.14 + vec3(0.012, 0.018, 0.045);
    if (preset == 2) return mix(COL_B, COL_C, 0.25);
    if (preset == 3) return COL_B * 0.11 + COL_A * 0.07 + vec3(0.008, 0.015, 0.035);
    if (preset == 4) return mix(COL_B, vec3(1.0), 0.25) * 0.55;
    return COL_B * 0.2 + COL_A * 0.1 + vec3(0.012, 0.006, 0.03);
}

float height(vec3 d) {
    // ползунок градиента: чем больше, тем выше поднимается цвет горизонта
    return pow(clamp(d.y, 0.0, 1.0), mix(0.3, 1.6, GRAD));
}

vec3 galaxy(vec3 d) {
    vec3 zenith = COL_A * 0.07 + vec3(0.008, 0.004, 0.022);
    vec3 col = mix(horizonColor(0), zenith, height(d));
    vec3 n = normalize(vec3(0.45, 0.55, 0.7));
    float band = exp(-pow(dot(d, n) * 2.2, 2.0));
    vec3 q = d * 2.4 + vec3(TIME * 0.012, -TIME * 0.008, TIME * 0.01);
    float warp = fbm(q * 1.3);
    float cloud = fbm(q * 1.8 + warp * 1.9);
    float other = fbm(q * 2.7 - warp * 1.4 + 7.0);
    vec3 tint = mix(COL_A, COL_B, smoothstep(0.35, 0.65, other));
    float nebula = smoothstep(0.34, 0.72, cloud) * (0.45 + 0.9 * band);
    col += tint * nebula * 1.15 * CLOUD_A;
    col += tint * band * (0.08 + 0.12 * GLOW) * CLOUD_A;
    col += COL_C * pow(smoothstep(0.42, 0.75, cloud * other * 2.0), 2.0) * band * GLOW * 1.2 * CLOUD_A;
    // тёмные пылевые прожилки
    col *= 1.0 - 0.45 * band * smoothstep(0.48, 0.7, fbm(q * 4.0 + 3.0)) * CLOUD_A;
    col += stars(d, 1.0 + band * 1.4);
    return col;
}

vec3 night(vec3 d) {
    vec3 zenith = COL_A * 0.035 + vec3(0.004, 0.006, 0.018);
    vec3 col = mix(horizonColor(1), zenith, height(d));
    vec3 moon = normalize(vec3(-0.45, 0.55, -0.7));
    float dist = length(d - moon);
    float disk = 1.0 - smoothstep(0.052, 0.056, dist);
    float crater = fbm(d * 60.0);
    col += stars(d, 1.1) * (1.0 - disk);
    col = mix(col, mix(vec3(0.95), COL_C, 0.18) * (0.72 + 0.45 * crater), disk);
    col += mix(COL_B, vec3(1.0), 0.3) * (exp(-dist * 9.0) * 0.45 + exp(-dist * 2.5) * 0.12) * GLOW * (1.0 - disk);
    float cloud = smoothstep(0.48, 0.85, fbm(d * vec3(2.0, 6.0, 2.0) + vec3(TIME * 0.02, 0.0, TIME * 0.008)));
    col = mix(col, horizonColor(1) * 1.5 + COL_A * 0.06, cloud * 0.55 * CLOUD_A * smoothstep(0.0, 0.15, d.y));
    return col;
}

vec3 sunset(vec3 d) {
    float h = height(d);
    vec3 col = mix(horizonColor(2), mix(COL_B, COL_A, 0.65) * 0.75, smoothstep(0.0, 0.35, h));
    col = mix(col, COL_A * 0.28 + vec3(0.02, 0.01, 0.06), smoothstep(0.3, 0.95, h));
    vec3 sun = normalize(vec3(0.75, 0.1 + 0.008 * sin(TIME * 0.2), 0.3));
    float dist = length(d - sun);
    vec3 warm = mix(COL_C, vec3(1.0, 0.97, 0.9), 0.45);
    col += warm * (exp(-dist * 6.0) * 0.55 + exp(-dist * 1.8) * 0.22) * GLOW;
    col = mix(col, warm * 1.15, 1.0 - smoothstep(0.085, 0.092, dist));
    col += stars(d, 0.7) * smoothstep(0.3, 0.8, d.y);
    // слоистые облака, подсвеченные солнцем снизу
    vec2 plane = d.xz / (max(d.y, 0.0) + 0.16);
    float n = fbm(vec3(plane * vec2(0.9, 1.7) + vec2(TIME * 0.025, 0.0), TIME * 0.006));
    float cloud = smoothstep(0.48, 0.78, n) * smoothstep(0.01, 0.1, d.y) * (1.0 - smoothstep(0.55, 0.9, d.y));
    vec3 lit = mix(COL_A * 0.3, mix(COL_B, COL_C, 0.5), exp(-dist * 1.4));
    lit += warm * pow(max(0.0, 1.0 - dist), 3.0) * GLOW * 0.5;
    col = mix(col, lit, cloud * 0.85 * CLOUD_A);
    return col;
}

vec3 aurora(vec3 d) {
    vec3 col = mix(horizonColor(3), vec3(0.004, 0.008, 0.022) + COL_A * 0.02, height(d));
    col += stars(d, 0.85);
    float haze = smoothstep(0.45, 0.85, fbm(d * 2.5 + vec3(TIME * 0.015)));
    col += COL_B * haze * 0.09 * CLOUD_A;
    vec2 around = normalize(d.xz + vec2(1e-5));
    for (int i = 0; i < 3; i++) {
        float k = float(i);
        // направление по кругу через (cos, sin), чтобы не было шва
        vec3 p = vec3(around * (1.6 + k * 0.5), TIME * 0.05 + k * 7.0);
        float wave = fbm(p) - 0.5;
        float base = 0.17 + k * 0.13 + wave * 0.45;
        float above = d.y - base;
        float shape = above < 0.0 ? exp(-above * above * 900.0) : exp(-above * (7.0 - k));
        float rays = noise(vec3(around * 38.0 + wave * 9.0, TIME * 0.35 + k * 3.0));
        rays = 0.35 + 0.95 * rays * rays;
        float patches = smoothstep(0.3, 0.7, noise(vec3(around * 2.2, TIME * 0.09 + k * 11.0)));
        vec3 tint = mix(COL_A, COL_B, smoothstep(0.0, 0.12, above));
        tint = mix(tint, COL_C, smoothstep(0.1, 0.35, above));
        float power = shape * rays * (0.25 + 0.75 * patches) * (1.0 - k * 0.2);
        col += tint * power * (0.65 + 0.7 * GLOW) * AURORA_A * smoothstep(-0.02, 0.08, d.y);
    }
    return col;
}

vec3 crystal(vec3 d) {
    vec3 col = mix(horizonColor(4), COL_A * 0.16 + vec3(0.008, 0.015, 0.05), height(d));
    // грани кристаллов: ячейки Вороного, медленно плывущие по небу
    vec3 p = d * 4.5 + vec3(TIME * 0.018, TIME * 0.009, -TIME * 0.013);
    vec3 cell = floor(p);
    vec3 f = fract(p);
    float first = 9.0;
    float second = 9.0;
    vec3 id = vec3(0.0);
    for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
        vec3 o = vec3(x, y, z);
        float dist = length(o + hash3(cell + o) - f);
        if (dist < first) {
            second = first;
            first = dist;
            id = cell + o;
        } else if (dist < second) {
            second = dist;
        }
    }
    float shine = 0.5 + 0.5 * sin(TIME * 0.7 + hash(id) * 40.0);
    vec3 face = mix(COL_A, COL_B, hash(id + 2.0));
    float up = smoothstep(-0.02, 0.3, d.y);
    col += face * (0.05 + 0.2 * shine * shine) * up * CLOUD_A;
    float edge = 1.0 - smoothstep(0.0, 0.05, second - first);
    float around = exp(-(second - first) * 11.0);
    col += mix(COL_C, vec3(1.0), 0.35) * (edge * 0.35 + around * 0.22 * GLOW) * (0.4 + 0.6 * shine) * up * CLOUD_A;
    float mist = smoothstep(0.4, 0.85, fbm(d * 3.0 + vec3(0.0, TIME * 0.02, 0.0)));
    col += mix(COL_B, vec3(1.0), 0.4) * mist * 0.12 * CLOUD_A;
    col += stars(d, 0.8) * (1.0 + 0.5 * shine);
    return col;
}

vec3 sky(int preset, vec3 d) {
    if (preset == 1) return night(d);
    if (preset == 2) return sunset(d);
    if (preset == 3) return aurora(d);
    if (preset == 4) return crystal(d);
    return galaxy(d);
}

void main() {
    vec3 d = normalize(skyDir);
    int preset = int(ModelOffset.x + 0.5);
    int previous = int(ModelOffset.y + 0.5);
    float blend = ModelOffset.z;
    vec3 col = sky(preset, d);
    // плавный переход при смене пресета
    if (blend < 0.999) col = mix(sky(previous, d), col, smoothstep(0.0, 1.0, blend));
    // ниже горизонта спокойно гаснет
    col *= 1.0 - 0.55 * smoothstep(0.0, 0.5, -d.y);
    float grey = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(grey), col, SATUR) * BRIGHT;
    // лёгкий шум против полос на градиентах
    col += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0;
    fragColor = vec4(clamp(col, 0.0, 1.0), ColorModulator.a);
}
