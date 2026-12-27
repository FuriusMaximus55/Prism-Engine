#version 150

uniform sampler2D Sampler0;
uniform sampler2D SceneDepth;
uniform vec4 ColorModulator;
uniform vec2 TargetSize;
uniform float DepthTest;
uniform float Soft;
uniform mat4 ProjMat;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

// Distance along the view axis of a depth buffer value
float linear(float depth) {
    return ProjMat[3][2] / (depth * 2.0 - 1.0 + ProjMat[2][2]);
}

void main() {
    // Manual depth test, the glow buffer has no depth attachment of its own
    if (DepthTest > 0.5 && gl_FragCoord.z > texture(SceneDepth, gl_FragCoord.xy / TargetSize).r) {
        discard;
    }
    fragColor = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (Soft > 0.0) {
        float wall = linear(texture(SceneDepth, gl_FragCoord.xy / TargetSize).r);
        fragColor.a *= clamp((wall - linear(gl_FragCoord.z)) / Soft, 0.0, 1.0);
    }
    // Empty texels must not hide what is behind solid particles
    if (fragColor.a < 0.004) discard;
}
