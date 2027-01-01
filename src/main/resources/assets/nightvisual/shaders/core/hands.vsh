#version 330

in vec3 Position;
in vec4 Color;

void main() {
    // вершины уже в координатах экрана
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
