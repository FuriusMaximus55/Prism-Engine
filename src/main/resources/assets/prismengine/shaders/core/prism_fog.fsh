#version 150

uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;
// Center of the volume, relative to the camera
uniform vec3 Center;
// Radius, half height, shape (0 sphere, 1 box, 2 cylinder) and time
uniform vec4 Size;
// Density, soft edge, amount of noise and size of the wisps
uniform vec4 Look;
uniform vec3 Drift;
uniform vec3 Camera;
uniform vec4 Tint;
// Ambient brightness, emission, samples and layers of noise
uniform vec4 Shade;
// Size of the image the rays are computed on
uniform vec2 FogSize;
uniform vec4 Light0, Light1, Light2, Light3;
uniform vec3 Color0, Color1, Color2, Color3;

// Gusts that part the fog: apex and age, direction and half angle, then range, speed, hold and recovery
uniform vec4 GustFrom0, GustFrom1, GustFrom2, GustFrom3;
uniform vec4 GustAim0, GustAim1, GustAim2, GustAim3;
uniform vec4 GustReach0, GustReach1, GustReach2, GustReach3;

in vec2 uv;
out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.17, 0.23));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float sum = 0.0, weight = 0.5, total = 0.0;
    for (int i = 0; i < int(Shade.w); i++) {
        sum += noise(p) * weight;
        total += weight;
        // The finer layers slide past the coarse ones, so the wisps change shape instead of just moving
        p = p * 2.13 + vec3(1.7, 9.2, 4.1) - Size.w * Drift * 0.25;
        weight *= 0.5;
    }
    return sum / total;
}

vec3 unproject(float depth) {
    vec4 p = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// Entry and exit of the ray, the exit being before the entry when it misses
vec2 slab(float origin, float direction, float half_) {
    float inv = 1.0 / (abs(direction) < 1e-5 ? 1e-5 : direction);
    float a = (-half_ - origin) * inv, b = (half_ - origin) * inv;
    return vec2(min(a, b), max(a, b));
}

vec2 round_(vec3 o, vec3 d, float radius) {
    float a = dot(d, d), b = dot(o, d), c = dot(o, o) - radius * radius;
    float h = b * b - a * c;
    if (a < 1e-6) return c < 0.0 ? vec2(-1e9, 1e9) : vec2(1.0, -1.0);
    if (h < 0.0) return vec2(1.0, -1.0);
    h = sqrt(h);
    return vec2(-b - h, -b + h) / a;
}

vec2 intersect(vec3 o, vec3 d) {
    if (Size.z < 0.5) return round_(o, d, Size.x);
    vec2 y = slab(o.y, d.y, Size.y);
    if (Size.z < 1.5) {
        vec2 x = slab(o.x, d.x, Size.x), z = slab(o.z, d.z, Size.x);
        return vec2(max(max(x.x, y.x), z.x), min(min(x.y, y.y), z.y));
    }
    vec2 side = round_(vec3(o.x, 0.0, o.z), vec3(d.x, 0.0, d.z), Size.x);
    return vec2(max(side.x, y.x), min(side.y, y.y));
}

vec3 lit(vec3 p, vec4 light, vec3 color) {
    if (light.w <= 0.0) return vec3(0.0);
    float near = max(0.0, 1.0 - length(p - light.xyz) / light.w);
    return color * near * near * 1.6;
}

// How open a gust left the way at a point, the same shape the particles follow
float parted(vec3 p, vec4 from, vec4 aim, vec4 reach, inout vec3 shoved) {
    if (reach.x <= 0.0) return 0.0;
    vec3 o = p - from.xyz;
    vec3 flatO = vec3(o.x, o.y * 0.55, o.z), flatD = vec3(aim.x, aim.y * 0.55, aim.z);
    float distance_ = length(flatO);
    float tau = from.w - distance_ / reach.y;
    if (tau <= 0.0 || distance_ > reach.x) return 0.0;
    float along = dot(flatO, flatD) / max(1e-4, distance_ * length(flatD));
    float off = degrees(acos(clamp(along, -1.0, 1.0)));
    float side = distance_ < 1.0 ? 1.0 : 1.0 - smoothstep(0.0, 1.0, (off - aim.w) / 14.0);
    float open = side * (1.0 - smoothstep(reach.x * 0.8, reach.x, distance_))
            * (1.0 - exp(-tau / 0.035)) * (1.0 - smoothstep(reach.z, reach.z + reach.w, tau));
    vec3 radial = o - aim.xyz * dot(o, aim.xyz);
    shoved += radial / max(0.3, length(radial)) * open * 1.4;
    return open;
}

void main() {
    vec3 origin = unproject(0.0);
    vec3 ray = unproject(1.0) - origin;
    vec3 dir = normalize(ray);
    // The same depth pixel the composite will compare against, without rounding doubts
    ivec2 pixel = ivec2((floor(gl_FragCoord.xy) + 0.5) / FogSize * vec2(textureSize(DepthSampler, 0)) - 0.25);
    float depth = texelFetch(DepthSampler, pixel, 0).r;
    float wall = depth < 1.0 ? length(unproject(depth) - origin) : 1e9;

    vec3 local = origin - Center;
    vec2 hit = intersect(local, dir);
    float from = max(hit.x, 0.0), to = min(hit.y, wall);
    if (to <= from) discard;

    float stride = (to - from) / Shade.z;
    // A different start for neighbouring pixels hides the steps
    float t = from + stride * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 color = vec3(0.0);
    float alpha = 0.0;
    for (int i = 0; i < int(Shade.z); i++, t += stride) {
        vec3 q = local + dir * t;
        float n;
        if (Size.z < 0.5) n = length(q) / Size.x;
        // Boxes and cylinders thin out towards the top only, fog is at its thickest on the ground
        else if (Size.z < 1.5) n = max(max(abs(q.x), abs(q.z)) / Size.x, max(q.y, 0.0) / Size.y);
        else n = max(length(q.xz) / Size.x, max(q.y, 0.0) / Size.y);
        float edge = 1.0 - smoothstep(1.0 - Look.y, 1.0, n);
        if (edge <= 0.0) continue;

        vec3 shoved = vec3(0.0);
        vec3 here = origin + dir * t;
        float open = parted(here, GustFrom0, GustAim0, GustReach0, shoved);
        open = max(open, parted(here, GustFrom1, GustAim1, GustReach1, shoved));
        open = max(open, parted(here, GustFrom2, GustAim2, GustReach2, shoved));
        open = max(open, parted(here, GustFrom3, GustAim3, GustReach3, shoved));
        // Reading the noise from where the fog came from makes the billows look dragged aside
        vec3 world = here + Camera - Drift * Size.w - shoved;
        vec3 at = world / Look.w;
        float shape = clamp((fbm(at) - 0.5) * 3.2 + 0.5, 0.0, 1.0);
        // The noise eats into the volume, so the outline breaks into billows instead of staying round
        float body = clamp(edge * (1.0 + Look.z) - (1.0 - shape) * Look.z * 1.25, 0.0, 1.0);
        float density = Look.x * body * mix(1.0, 0.4 + 1.2 * shape, Look.z);
        // Emptied in the middle, bunched up at the edges of the opening
        // Squared: thick fog looks full long before it is, this keeps the way visible while it fills back in
        float kept = 1.0 - 0.97 * open;
        density *= kept * kept * (1.0 + 0.8 * open * (1.0 - open));
        if (density <= 0.001) continue;
        float a = 1.0 - exp(-density * stride * 1.4);

        vec3 p = Center + q;
        // Brighter towards the top, a cheap stand in for the light of the sky reaching into it
        float height = clamp(q.y / Size.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 ambient = vec3(mix(Shade.x * (0.7 + 0.4 * height), 1.0, Shade.y));
        vec3 glow = lit(p, Light0, Color0) + lit(p, Light1, Color1) + lit(p, Light2, Color2) + lit(p, Light3, Color3);
        // What sits under a thick billow is darker: one coarse sample above is enough to give it volume
        float shadow = 1.0 - 0.55 * Look.z * smoothstep(0.35, 0.7, noise(at + vec3(0.0, 0.65, 0.0))) * (1.0 - Shade.y * 0.6);
        color += (1.0 - alpha) * a * (Tint.rgb * ambient * shadow + glow * (0.4 + 0.6 * Tint.rgb));
        alpha += (1.0 - alpha) * a;
        if (alpha > 0.98) break;
    }
    fragColor = vec4(color, alpha) * Tint.a;
}
