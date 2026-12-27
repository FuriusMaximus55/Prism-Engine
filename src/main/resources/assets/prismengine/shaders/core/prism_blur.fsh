#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 Dir;
uniform float Intensity;

in vec2 uv;
out vec4 fragColor;

void main() {
    // 9 tap gaussian folded into 5 lookups through bilinear filtering
    vec3 sum = texture(DiffuseSampler, uv).rgb * 0.2270270;
    sum += (texture(DiffuseSampler, uv + Dir * 1.3846154).rgb
            + texture(DiffuseSampler, uv - Dir * 1.3846154).rgb) * 0.3162162;
    sum += (texture(DiffuseSampler, uv + Dir * 3.2307692).rgb
            + texture(DiffuseSampler, uv - Dir * 3.2307692).rgb) * 0.0702703;
    fragColor = vec4(sum * Intensity, 1.0);
}
