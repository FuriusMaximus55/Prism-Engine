#version 150

uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
uniform vec3 CameraPos;
// Relative to the camera, like the positions rebuilt from depth
uniform vec3 Center;
uniform vec4 Color;
uniform float Radius;
uniform float Trail;
uniform float Grid;

in vec2 uv;
out vec4 fragColor;

void main() {
    float depth = texture(DepthSampler, uv).r;
    vec4 view = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 position = view.xyz / view.w;
    // Derivatives are taken before any branch
    vec3 normal = normalize(cross(dFdx(position), dFdy(position)));
    float pixel = length(fwidth(position));
    if (depth >= 1.0) discard;

    float behind = Radius - length(position - Center);
    if (behind < -1.0 || behind > Trail + 2.0) discard;
    if (dot(normal, position) > 0.0) normal = -normal;

    float front = smoothstep(-0.3, 0.0, behind) * (1.0 - smoothstep(0.0, 0.8, behind));
    float fade = clamp(1.0 - behind / Trail, 0.0, 1.0) * step(0.0, behind);

    // Outlines of the block faces
    vec3 world = position + CameraPos;
    vec3 edge = abs(fract(world + 0.5) - 0.5);
    float thick = 0.025;
    vec3 lines = (1.0 - smoothstep(vec3(thick), vec3(thick + min(pixel, 0.2)), edge))
            * (1.0 - step(0.7, abs(normal)));
    float line = max(lines.x, max(lines.y, lines.z));
    // Far away the lines would cover the whole face
    line *= clamp(1.2 - pixel * 6.0, 0.0, 1.0);

    // Whole blocks blink as the wave reaches them
    vec3 block = floor(world - normal * 0.05) + 0.5;
    float reached = Radius - length(block - CameraPos - Center);
    float random = fract(sin(dot(block, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
    float blink = step(0.0, reached) * (1.0 - smoothstep(0.0, 2.0, reached)) * (0.3 + 0.7 * random);

    float light = front * 1.3 + fade * fade * 0.22
            + Grid * (line * fade * 0.9 + blink * 0.6);
    vec3 color = Color.rgb * light + vec3(front * front * front * 0.5);
    fragColor = vec4(color * Color.a, 1.0);
}
