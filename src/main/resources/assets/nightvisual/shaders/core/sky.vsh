#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;

out vec3 skyDir;

void main() {
    skyDir = Position;
    vec4 pos = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // на самую дальнюю глубину: небо видно только там, где нет ни блоков, ни игроков
    pos.z = pos.w * 0.999999;
    gl_Position = pos;
}
