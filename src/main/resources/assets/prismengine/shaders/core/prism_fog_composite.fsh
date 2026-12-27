#version 150

uniform sampler2D FogSampler;
uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
uniform vec2 FogSize;

in vec2 uv;
out vec4 fragColor;

float distanceAt(ivec2 pixel) {
    ivec2 size = textureSize(DepthSampler, 0);
    pixel = clamp(pixel, ivec2(0), size - 1);
    float depth = texelFetch(DepthSampler, pixel, 0).r;
    vec2 at = (vec2(pixel) + 0.5) / vec2(size);
    vec4 p = InvViewProj * vec4(vec3(at, depth) * 2.0 - 1.0, 1.0);
    return depth < 1.0 ? length(p.xyz / p.w) : 1000.0;
}

void main() {
    // The four nearest fog pixels, trusting those that stopped at about the same distance as this one
    vec2 grid = uv * FogSize - 0.5;
    vec2 base = floor(grid), f = grid - base;
    float here = distanceAt(ivec2(gl_FragCoord.xy));
    vec2 full = vec2(textureSize(DepthSampler, 0));
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int x = 0; x < 2; x++) {
        for (int y = 0; y < 2; y++) {
            vec2 at = (base + vec2(x, y) + 0.5) / FogSize;
            float weight = (x == 0 ? 1.0 - f.x : f.x) * (y == 0 ? 1.0 - f.y : f.y) + 0.001;
            weight /= 0.05 + abs(distanceAt(ivec2(at * full - 0.25)) - here) / max(here, 1.0) * 20.0;
            sum += texture(FogSampler, at) * weight;
            total += weight;
        }
    }
    fragColor = sum / total;
    if (fragColor.a < 0.002) discard;
}
