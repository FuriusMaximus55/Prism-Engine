#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 particleData;

//#prism_declare
void main() {
    particleData = vec4(0.0);
    texCoord0 = UV0;
    vertexColor = Color;
    vec3 position = Position;
    //#prism_apply position = prismDisplace(position, vec3(0.0), 1.0);
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
}
