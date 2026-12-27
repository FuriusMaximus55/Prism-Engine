#version 150

in vec3 Position;
in vec2 UV;
in vec3 Normal;
// xyz center relative to the camera, w longest side of the model
in vec4 CenterSize;
in vec4 Rotation;
in vec4 Color;
// x: age from 0 to 1, y: random number of the particle, z: frame of the sprite sheet
in vec4 Particle;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 Frames;
uniform float Solid;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 particleData;

vec3 turn(vec4 q, vec3 v) {
    return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v);
}

//#prism_declare
void main() {
    vec2 grid = max(Frames, vec2(1.0));
    float frame = floor(Particle.z * 255.0 + 0.5);
    texCoord0 = (UV + vec2(mod(frame, grid.x), floor(frame / grid.x))) / grid;
    particleData = vec4(Particle.xy, 0.0, 0.0);
    vec3 outward = turn(Rotation, Position * CenterSize.w);
    vec3 position = CenterSize.xyz + outward;
    vec3 normal = turn(Rotation, Normal);

    float shade = 0.55 + 0.45 * abs(dot(normal, normalize(vec3(0.35, 0.85, 0.4))));
    // Glowing models get brighter edges, which reads as a spectral shape
    float facing = abs(dot(normal, normalize(position + vec3(0.0001))));
    if (Solid < 0.5) shade *= 0.7 + 0.8 * (1.0 - facing);
    vertexColor = vec4(Color.rgb * shade, Color.a);
    //#prism_apply position = prismDisplace(position, outward, CenterSize.w * 0.5);
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
}
