#version 150

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
// Center and radius on screen, in texture coordinates
uniform vec4 Area;
// Strength, ring thickness, mode (0 wave, 1 heat, 2 lens) and time
uniform vec4 Bend;
// Distance to the center and radius, in blocks
uniform vec2 Range;

in vec2 uv;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec2 q = (uv - Area.xy) / Area.zw;
    float d = length(q);
    if (d >= 1.0) discard;
    // Whatever stands in front of the sphere is left alone
    float depth = texture(DepthSampler, uv).r;
    if (depth < 1.0) {
        vec4 view = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
        if (length(view.xyz / view.w) < Range.x - Range.y - 0.3) discard;
    }

    vec2 offset;
    float light = 0.0;
    if (Bend.z < 0.5) {
        float inner = 1.0 - Bend.y;
        float middle = (inner + 1.0) * 0.5;
        float ring = smoothstep(inner, middle, d) * (1.0 - smoothstep(middle, 1.0, d));
        offset = -q / max(d, 0.001) * Area.zw * ring * Bend.x * 0.3;
        light = ring * ring * Bend.x * 0.08;
    } else if (Bend.z < 1.5) {
        vec2 at = q * 5.0 + vec2(0.0, -Bend.w * 4.0);
        vec2 n = vec2(noise(at), noise(at * 1.3 + 17.0)) - 0.5;
        offset = n * Area.zw * Bend.x * 0.3 * (1.0 - d * d);
    } else {
        float k = 1.0 - d * d;
        offset = -q * Area.zw * k * k * Bend.x * 0.6;
    }
    float amount = length(offset);
    if (amount > 0.08) offset *= 0.08 / amount;

    // The channels bend slightly apart, like through glass
    fragColor = vec4(texture(SceneSampler, uv + offset * 1.12).r,
                     texture(SceneSampler, uv + offset).g,
                     texture(SceneSampler, uv + offset * 0.88).b, 1.0);
    fragColor.rgb += light;
}
