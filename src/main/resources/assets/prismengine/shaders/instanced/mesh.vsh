#version 150

// x: fraction around the axis, y: fraction across the surface
in vec2 Corner;
in vec4 CenterRadius;
// height, ring thickness, spin angle, texture scroll
in vec4 Params;
in vec4 Color;
in float Tile;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int Shape;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 particleData;

const float PI = 3.14159265;

//#prism_declare
void main() {
    particleData = vec4(0.0);
    float angle = Params.z + Corner.x * 2.0 * PI;
    float radius = CenterRadius.w;
    float y = 0.0;
    vertexColor = Color;

    if (Shape == 0) {
        radius = max(0.0, radius - Params.y * (1.0 - Corner.y));
    } else if (Shape == 1) {
        float latitude = PI * (Corner.y - 0.5);
        y = radius * sin(latitude);
        radius *= cos(latitude);
    } else {
        y = Params.x * Corner.y;
        vertexColor.a *= 1.0 - Corner.y;
    }

    vec3 position = CenterRadius.xyz + vec3(cos(angle) * radius, y, sin(angle) * radius);
    texCoord0 = vec2(Tile * Corner.x + Params.w, Corner.y);
    //#prism_apply position = prismDisplace(position, position - CenterRadius.xyz, CenterRadius.w);
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
}
