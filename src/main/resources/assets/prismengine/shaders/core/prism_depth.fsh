#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform float Depth;
uniform float Inside;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 toward;

out vec4 fragColor;

vec3 hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(hash3(i).x, hash3(i + vec3(1, 0, 0)).x, f.x);
    float b = mix(hash3(i + vec3(0, 1, 0)).x, hash3(i + vec3(1, 1, 0)).x, f.x);
    float c = mix(hash3(i + vec3(0, 0, 1)).x, hash3(i + vec3(1, 0, 1)).x, f.x);
    float d = mix(hash3(i + vec3(0, 1, 1)).x, hash3(i + vec3(1, 1, 1)).x, f.x);
    return mix(mix(a, b, f.y), mix(c, d, f.y), f.z);
}

float clouds(vec3 p) {
    return noise(p) * 0.55 + noise(p * 2.1) * 0.3 + noise(p * 4.3) * 0.15;
}

float stars(vec3 dir, float scale, float time) {
    vec3 p = dir * scale;
    vec3 i = floor(p);
    vec3 r = hash3(i);
    float d = length(fract(p) - 0.25 - r * 0.5);
    float twinkle = 0.65 + 0.35 * sin(time * (1.0 + r.y * 4.0) + r.z * 40.0);
    return step(0.86, r.x) * smoothstep(0.14, 0.0, d) * twinkle;
}

float open(vec2 uv) {
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return 0.0;
    return textureLod(Sampler0, uv, 0.0).a;
}

void main() {
    float mask = open(texCoord0);
    if (mask < 0.12) discard;
    float time = GameTime * 1200.0;
    vec3 tint = vertexColor.rgb;
    // Just outside the hole the edge of the ground is lit from below
    if (mask < 0.4) {
        float edge = smoothstep(0.12, 0.4, mask);
        fragColor = vec4(mix(vec3(0.03), tint, edge * edge), edge * vertexColor.a) * ColorModulator;
        return;
    }

    // How the picture moves across the surface, to follow the eye underneath it
    vec3 px = dFdx(toward), py = dFdy(toward);
    vec2 ux = dFdx(texCoord0), uy = dFdy(texCoord0);
    vec3 normal = normalize(cross(px, py));
    vec3 view = normalize(toward);
    if (dot(normal, view) > 0.0) normal = -normal;
    float fall = max(-dot(view, normal), 0.2);
    float a = dot(px, px), b = dot(px, py), c = dot(py, py);
    float det = a * c - b * b;
    vec3 along = (view / fall + normal) * Depth;
    vec2 r = vec2(dot(along, px), dot(along, py));
    vec2 s = det == 0.0 ? vec2(0.0) : vec2(c * r.x - b * r.y, a * r.y - b * r.x) / det;
    // Picture coordinates travelled from the surface to the bottom
    vec2 travel = ux * s.x + uy * s.y;

    float deep = 1.0;
    for (int i = 1; i <= 32; i++) {
        float d = float(i) / 32.0;
        if (open(texCoord0 + travel * d) < 0.4) {
            deep = d;
            break;
        }
    }
    vec2 at = texCoord0 + travel * deep;
    vec3 color;
    if (deep < 1.0) {
        // A wall of the hole: layered rock, lit more the closer it is to the bottom
        float rock = clouds(vec3(at * 38.0, deep * Depth * 2.2));
        color = vec3(0.16, 0.12, 0.1) * (0.35 + rock) * (1.0 - deep * 0.8);
        float glow = Inside < 0.5 ? 0.45 : Inside < 1.5 ? 1.15 : 0.35;
        color += tint * (Inside > 0.5 && Inside < 1.5 ? pow(deep, 0.8) : deep * deep) * glow * (0.6 + rock * 0.8);
        color += tint * smoothstep(0.05, 0.0, deep) * 0.5;
    } else if (Inside < 0.5) {
        vec3 sky = view;
        float cloud = clouds(vec3(at * 7.0, time * 0.08));
        color = tint * 0.03 + tint * smoothstep(0.42, 0.85, cloud) * 0.5;
        color += vec3(stars(sky, 60.0, time)) + tint * stars(sky.zxy, 28.0, time) * 1.4;
    } else if (Inside < 1.5) {
        float flow = clouds(vec3(at * 13.0 + vec2(0.0, time * 0.06), time * 0.12));
        float crust = clouds(vec3(at * 24.0 - vec2(time * 0.04, 0.0), 3.0));
        float vein = 1.0 - smoothstep(0.0, 0.16, abs(flow - 0.5));
        color = mix(tint * 0.55, tint * 1.25, smoothstep(0.35, 0.7, flow));
        color = mix(color, vec3(0.12, 0.03, 0.01), smoothstep(0.52, 0.68, crust) * (1.0 - vein));
        color += vec3(1.0, 0.85, 0.35) * vein * (0.6 + 0.2 * sin(time * 2.0 + flow * 20.0));
    } else {
        float first = clouds(vec3(at * 18.0, time * 0.35)), second = clouds(vec3(at * 18.0 + 7.0, -time * 0.3));
        float caustic = pow(1.0 - abs(first - second), 12.0);
        color = tint * 0.25 + mix(tint, vec3(1.0), 0.5) * caustic * 0.55;
    }
    fragColor = vec4(color, vertexColor.a) * ColorModulator;
}
