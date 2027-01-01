#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D DepthSampler;
in vec3 Position;
in vec4 Color;

// столько же, сколько в Hands.java
const vec2 GRID = vec2(48.0, 30.0);

void main() {
    vec2 size = vec2(textureSize(DepthSampler, 0));
    float scale = size.y / 768.0;
    // как далеко от руки ещё есть что рисовать
    float reach = max(TextureMat[1].x, TextureMat[1].z) * scale + 2.0;
    vec2 cell = floor(Color.rg * 255.0 + 0.5);
    vec2 from = cell / GRID * size - reach;
    vec2 to = (cell + 1.0) / GRID * size + reach;
    // 6 x 6 проб на клетку: это дёшево, вершин мало
    bool near = false;
    for (int x = 0; x < 6 && !near; x++) {
        for (int y = 0; y < 6 && !near; y++) {
            ivec2 p = ivec2(mix(from, to, vec2(x, y) / 5.0));
            near = texelFetch(DepthSampler, clamp(p, ivec2(0), ivec2(size) - 1), 0).r < 0.99999;
        }
    }
    // пустую клетку схлопываем в точку за экраном
    gl_Position = near ? vec4(Position.xy, 0.0, 1.0) : vec4(2.0, 2.0, 0.0, 1.0);
}
