#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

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

// Distance to the border between the two nearest cells
float crack(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    float first = 8.0, second = 8.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            for (int z = -1; z <= 1; z++) {
                vec3 cell = vec3(x, y, z);
                vec3 point = cell + hash3(i + cell) - f;
                float d = dot(point, point);
                if (d < first) {
                    second = first;
                    first = d;
                } else if (d < second) {
                    second = d;
                }
            }
    return sqrt(second) - sqrt(first);
}

float stars(vec3 dir, float scale, float time) {
    vec3 p = dir * scale;
    vec3 i = floor(p);
    vec3 r = hash3(i);
    float d = length(fract(p) - 0.25 - r * 0.5);
    float twinkle = 0.65 + 0.35 * sin(time * (1.0 + r.y * 4.0) + r.z * 40.0);
    return step(0.86, r.x) * smoothstep(0.14, 0.0, d) * twinkle;
}

void main() {
    float time = GameTime * 1200.0;
    vec3 view = normalize(toward);
    if (texCoord0.x > 11.0) {
        // A crack or the edge of a shard, catching the light
        fragColor = vec4(mix(vertexColor.rgb, vec3(1.0), 0.72), vertexColor.a) * ColorModulator;
        if (fragColor.a < 0.02) discard;
        return;
    }
    if (texCoord0.x > 8.0) {
        // A loose shard of glass: nearly clear, flashing as it turns towards the light
        vec3 face = normalize(cross(dFdx(toward), dFdy(toward)));
        vec3 bounce = reflect(view, face);
        float glint = pow(abs(dot(bounce, normalize(vec3(0.4, 0.8, 0.45)))), 18.0)
                + 0.6 * pow(abs(dot(bounce, normalize(vec3(-0.7, 0.2, -0.6)))), 30.0);
        float slant = pow(1.0 - abs(dot(face, view)), 2.0);
        vec3 glass = vertexColor.rgb * (0.22 + 0.5 * slant + 0.25 * clouds(bounce * 3.0)) + vec3(glint);
        float solid = clamp(0.28 + 0.4 * slant + glint, 0.0, 1.0);
        fragColor = vec4(glass, solid * vertexColor.a) * ColorModulator;
        if (fragColor.a < 0.02) discard;
        return;
    }
    bool inside = texCoord0.x > 1.5;
    float lat = (texCoord0.y - 0.5) * 3.14159265;
    float lon = (texCoord0.x - (inside ? 2.0 : 0.0)) * 6.2831853;
    vec3 normal = vec3(cos(lat) * cos(lon), sin(lat), cos(lat) * sin(lon));
    vec3 dir = view;
    vec3 theme = vertexColor.rgb;
    vec3 color;
    if (inside) {
        // The sky follows the view direction, so it looks endlessly far
        float turn = time * 0.015;
        vec3 sky = vec3(dir.x * cos(turn) - dir.z * sin(turn), dir.y, dir.x * sin(turn) + dir.z * cos(turn));
        float cloud = clouds(sky * 2.6 + vec3(0.0, time * 0.04, 0.0));
        float veil = smoothstep(0.45, 0.8, clouds(sky * 4.5 - cloud * 2.0));
        color = theme * 0.04 + theme * smoothstep(0.35, 0.85, cloud) * 0.45;
        color += mix(theme, vec3(1.0), 0.5) * veil * cloud * 0.35;
        color += vec3(stars(sky, 38.0, time)) + theme * stars(sky.zxy, 17.0, time) * 1.5;
        float horizon = exp(-abs(normal.y) * 9.0);
        color += theme * horizon * (0.55 + 0.25 * noise(normal * 14.0 + time));
    } else {
        float edge = crack(normal * 4.5);
        float pulse = 0.55 + 0.45 * sin(time * 2.0 - normal.y * 7.0 + noise(normal * 3.0) * 5.0);
        float line = smoothstep(0.07, 0.0, edge) * pulse;
        float rim = pow(1.0 - abs(dot(normal, -dir)), 3.0);
        color = theme * 0.025 + theme * clouds(normal * 5.0 + time * 0.1) * 0.09;
        color += mix(theme, vec3(1.0), 0.35) * line + theme * rim * 1.1;
        color += theme * smoothstep(0.25, 0.0, edge) * pulse * 0.25;
    }
    fragColor = vec4(color, vertexColor.a) * ColorModulator;
    if (fragColor.a < 0.02) discard;
}
