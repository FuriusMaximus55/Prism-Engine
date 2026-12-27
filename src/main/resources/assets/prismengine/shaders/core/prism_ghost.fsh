#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 skin = texture(Sampler0, texCoord0);
    // Empty texels are not part of the body
    if (skin.a < 0.1) discard;
    // Only a hint of the detail of the texture, so dark mobs leave a visible image too
    float shade = 0.55 + 0.45 * dot(skin.rgb, vec3(0.299, 0.587, 0.114));
    fragColor = vec4(vertexColor.rgb * shade, vertexColor.a) * ColorModulator;
}
