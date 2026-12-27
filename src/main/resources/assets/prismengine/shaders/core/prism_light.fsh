#version 150

uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
uniform float Strength;
// xyz relative to the camera, w is the radius
uniform vec4 Light0;
uniform vec3 Color0;
uniform vec4 Light1;
uniform vec3 Color1;
uniform vec4 Light2;
uniform vec3 Color2;
uniform vec4 Light3;
uniform vec3 Color3;
uniform vec4 Light4;
uniform vec3 Color4;
uniform vec4 Light5;
uniform vec3 Color5;
uniform vec4 Light6;
uniform vec3 Color6;
uniform vec4 Light7;
uniform vec3 Color7;

in vec2 uv;
out vec4 fragColor;

vec3 light(vec4 source, vec3 color, vec3 position, vec3 normal) {
    if (source.w <= 0.0) return vec3(0.0);
    vec3 to = source.xyz - position;
    float distance = length(to);
    float fade = clamp(1.0 - distance * distance / (source.w * source.w), 0.0, 1.0);
    // Faces turned away keep a little light, there are no shadows to hide hard edges
    float facing = clamp(dot(normal, to / max(distance, 0.001)) * 0.75 + 0.25, 0.0, 1.0);
    return color * fade * fade * facing;
}

void main() {
    float depth = texture(DepthSampler, uv).r;
    vec4 view = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 position = view.xyz / view.w;
    vec3 normal = normalize(cross(dFdx(position), dFdy(position)));
    if (depth >= 1.0) discard;
    if (dot(normal, position) > 0.0) normal = -normal;

    vec3 sum = vec3(0.0);
    sum += light(Light0, Color0, position, normal);
    sum += light(Light1, Color1, position, normal);
    sum += light(Light2, Color2, position, normal);
    sum += light(Light3, Color3, position, normal);
    sum += light(Light4, Color4, position, normal);
    sum += light(Light5, Color5, position, normal);
    sum += light(Light6, Color6, position, normal);
    sum += light(Light7, Color7, position, normal);
    fragColor = vec4(sum * Strength, 1.0);
}
