#version 150

in vec2 Corner;
in vec4 CenterSize;
in vec4 Color;
// x: age from 0 to 1, y: random number of the sprite
in vec4 Particle;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 CameraRight;
uniform vec3 CameraUp;
// Columns and rows of the sprite sheet
uniform vec2 Frames;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 particleData;

//#prism_declare
void main() {
    vec2 grid = max(Frames, vec2(1.0));
    float frame = floor(Particle.z * 255.0 + 0.5);
    vec2 uv = vec2(Corner.x * 0.5 + 0.5, 0.5 - Corner.y * 0.5);
    texCoord0 = (uv + vec2(mod(frame, grid.x), floor(frame / grid.x))) / grid;
    vertexColor = Color;
    particleData = vec4(Particle.xy, 0.0, 0.0);
    vec3 outward = (CameraRight * Corner.x + CameraUp * Corner.y) * CenterSize.w;
    vec3 position = CenterSize.xyz + outward;
    //#prism_apply position = prismDisplace(position, outward, CenterSize.w);
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
}
