#version 150

in vec2 Corner;

uniform vec4 Tint;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 particleData;

void main() {
    particleData = vec4(0.0);
    gl_Position = vec4(Corner, 0.0, 1.0);
    // Graph coordinates grow downwards
    texCoord0 = vec2(Corner.x * 0.5 + 0.5, 0.5 - Corner.y * 0.5);
    vertexColor = Tint;
}
