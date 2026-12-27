package com.furiusmax.prismengine.core.shader;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a graph into a GLSL 1.50 fragment shader
 * <p>
 * Every node yields a {@code vec4}, so any output can be wired into any input. Editable values are passed
 * as uniforms: dragging a slider never recompiles, only changing the wiring does
 */
public final class GlslCompiler {
    public static final int MAX_VALUES = 200;
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    /**
     * @param source fragment shader
     * @param values content of the {@code V} uniform array, four floats per slot
     * @param textures materials bound to {@code Tex0..Tex3}
     * @param solid whether it covers what is behind instead of adding light
     * @param vertex code moving the vertices, {@code null} when the shape is untouched
     * @param params uniform slots that code can override
     */
    public record Program(String source, float[] values, List<String> textures, boolean solid, String vertex,
                          List<Param> params) {}

    /** A named value and the uniform slot holding it */
    public record Param(String name, int slot) {}

    private GlslCompiler() {}

    /**
     * @param preview id of a node to show on its own, {@code null} to compile the whole shader
     * @throws IllegalArgumentException if the graph has too many editable values
     */
    public static Program compile(ShaderGraph source, String preview) {
        ShaderGraph graph = source.expanded();
        List<Param> params = new ArrayList<>();
        String target = preview == null ? graph.output() : preview;
        Map<String, Integer> names = new LinkedHashMap<>();
        List<float[]> values = new ArrayList<>();
        List<String> textures = new ArrayList<>();
        StringBuilder body = new StringBuilder(), functions = new StringBuilder();
        emit(graph, target, names, values, textures, body, functions, params);

        // Vertices get their own copy of the blocks feeding the movement inputs
        String displace = null;
        ShaderGraph.Node result0 = graph.nodes().get(graph.output());
        String push = result0.links().get("push"), move = result0.links().get("offset");
        if (graph.kind() == ShaderGraph.Kind.MATERIAL && preview == null && (push != null || move != null)) {
            Map<String, Integer> local = new LinkedHashMap<>();
            StringBuilder moves = new StringBuilder(), helpers = new StringBuilder();
            if (push != null) emit(graph, push, local, values, textures, moves, helpers, params);
            if (move != null) emit(graph, move, local, values, textures, moves, helpers, params);
            NodeType.Input strength = result0.type().input("strength");
            values.add(result0.value(strength));
            displace = helpers + "\nvec3 prismDisplace(vec3 position, vec3 outward, float size) {\n"
                    + "    vec2 uv = texCoord0;\n" + moves
                    + "    float amount = V[" + (values.size() - 1) + "].x;\n"
                    + (push == null ? "" : "    position += outward * n" + local.get(push) + ".r * amount;\n")
                    + (move == null ? "" : "    position += n" + local.get(move) + ".xyz * amount * size;\n")
                    + "    return position;\n}\n";
        }
        if (values.size() > MAX_VALUES) throw new IllegalArgumentException("too many values in one graph");

        String result = "n" + names.get(target);
        boolean screen = graph.kind() == ShaderGraph.Kind.SCREEN;
        boolean solid = false;
        if (preview != null && !target.equals(graph.output())) {
            body.append("    fragColor = vec4(").append(result).append(".rgb * clamp(").append(result)
                    .append(".a, 0.0, 1.0), 1.0);\n");
        } else if (screen) {
            body.append("    fragColor = vec4(").append(result).append(".rgb, 1.0);\n");
        } else {
            ShaderGraph.Node out = graph.nodes().get(graph.output());
            boolean tint = out.choice(out.type().input("tint")).equals("yes");
            solid = out.choice(out.type().input("blend")).equals("solid");
            String color = tint ? result + " * vertexColor" : "vec4(" + result + ".rgb, " + result + ".a * vertexColor.a)";
            if (preview != null) {
                // Glowing materials are shown over black, solid ones over a checkerboard
                String back = solid ? "vec3(0.22 + 0.1 * mod(floor(uv.x * 8.0) + floor(uv.y * 8.0), 2.0))" : "vec3(0.0)";
                String blend = solid ? "mix(" + back + ", shaded.rgb, clamp(shaded.a, 0.0, 1.0))" : "shaded.rgb * shaded.a";
                body.append("    vec4 shaded = ").append(color).append(";\n")
                        .append("    fragColor = vec4(").append(blend).append(", 1.0);\n");
            } else {
                body.append("    fragColor = ").append(color).append(" * ColorModulator;\n");
            }
        }

        float[] packed = new float[Math.max(1, values.size()) * 4];
        for (int i = 0; i < values.size(); i++) System.arraycopy(values.get(i), 0, packed, i * 4, values.get(i).length);
        String count = Integer.toString(Math.max(1, values.size()));
        String vertex = displace == null ? null : UNIFORMS.replace("$COUNT", count) + DEFINES + HELPERS + displace;
        String fragment = "#version 150\n" + UNIFORMS.replace("$COUNT", count) + VARYINGS
                + (screen ? NO_PARTICLE : DEFINES) + HELPERS
                + functions
                + "\nvoid main() {\n"
                + "    if (DepthTest > 0.5 && gl_FragCoord.z > texture(SceneDepth, gl_FragCoord.xy / TargetSize).r) discard;\n"
                + "    vec2 uv = texCoord0;\n"
                + body
                // Only the depth pass of solid materials raises it above zero
                + "    if (fragColor.a < Cutoff) discard;\n"
                + "}\n";
        return new Program(fragment, packed, textures, solid, vertex, params);
    }

    private static void emit(ShaderGraph graph, String id, Map<String, Integer> names, List<float[]> values,
                             List<String> textures, StringBuilder body, StringBuilder functions, List<Param> params) {
        if (names.containsKey(id)) return;
        ShaderGraph.Node node = graph.nodes().get(id);
        for (String from : node.links().values()) emit(graph, from, names, values, textures, body, functions, params);

        // Inputs are resolved in declaration order, so the value slots of equal graphs always match
        Map<String, String> expressions = new HashMap<>();
        for (NodeType.Input input : node.type().inputs()) {
            String link = node.links().get(input.name());
            String linked = link == null ? null : "n" + names.get(link);
            String expression = switch (input.type()) {
                case NUMBER -> {
                    if (linked != null) yield linked + ".r";
                    values.add(node.value(input));
                    parameter(node, values.size() - 1, params);
                    yield "V[" + (values.size() - 1) + "].x";
                }
                case COLOR -> {
                    if (linked != null) yield linked;
                    values.add(node.value(input));
                    parameter(node, values.size() - 1, params);
                    yield "V[" + (values.size() - 1) + "]";
                }
                case COORDS -> linked == null ? "uv" : linked + ".xy";
                case SOURCE -> linked == null ? input.options().get(0) : linked;
                case CHOICE -> Integer.toString(input.options().indexOf(node.choice(input)));
                case TEXTURE -> {
                    String texture = node.choice(input);
                    if (!textures.contains(texture)) textures.add(texture);
                    yield "Tex" + textures.indexOf(texture);
                }
                case NAME -> "";
                case CODE -> {
                    // Each code block becomes its own function, errors report the line inside it
                    String function = "user" + names.size();
                    String code = node.choice(input).strip();
                    if (!code.contains("return")) code = "return toColor(" + code.replaceAll(";+$", "") + "\n);";
                    functions.append("\nvec4 ").append(function)
                            .append("(vec2 uv, vec4 a, vec4 b, vec4 c, vec4 d) {\n#line 0\n").append(code).append("\n}\n");
                    yield function;
                }
            };
            expressions.put(input.name(), expression);
        }
        Matcher matcher = PLACEHOLDER.matcher(node.type().code());
        StringBuilder code = new StringBuilder();
        while (matcher.find()) matcher.appendReplacement(code, Matcher.quoteReplacement(expressions.get(matcher.group(1))));
        matcher.appendTail(code);

        int name = names.size();
        names.put(id, name);
        body.append("    vec4 n").append(name).append(" = ").append(code).append(";\n");
    }

    private static final String UNIFORMS = """
            uniform sampler2D Tex0;
            uniform sampler2D Tex1;
            uniform sampler2D Tex2;
            uniform sampler2D Tex3;
            uniform sampler2D Scene;
            uniform sampler2D SceneDepth;
            uniform sampler2D WorldDepth;
            uniform sampler2D History;
            uniform mat4 InvViewProj;
            uniform vec3 CameraPos;
            uniform vec4 ColorModulator;
            uniform vec2 TargetSize;
            uniform float DepthTest;
            uniform float Cutoff;
            uniform float Time;
            uniform vec4 V[$COUNT];
            """;

    private static final String VARYINGS = """
            in vec2 texCoord0;
            in vec4 vertexColor;
            in vec4 particleData;
            out vec4 fragColor;
            """;

    /** Screen shaders have no sprite behind a pixel */
    private static final String NO_PARTICLE = """
            #define particleAge 0.0
            #define particleRandom 0.0
            """;

    private static final String DEFINES = """
            #define particleAge particleData.x
            #define particleRandom particleData.y
            """;

    private static final String HELPERS = """

            float pHash(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }

            /* What a random number belongs to: a sprite, or a whole cell such as a block */
            ivec3 pCell(int each, vec3 where, float particle) {
                return each == 1 ? ivec3(floor(where + 0.0005)) : ivec3(int(particle * 1048575.0), 0, 0);
            }

            /* Integer hash, stable even far from the world origin. A period above zero rerolls over time */
            float pRandom(ivec3 cell, float every, float seed) {
                uint turn = every > 0.0 ? uint(int(floor(Time / every))) : 0u;
                uint h = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u
                        ^ turn * 1979697957u ^ uint(int(seed * 100.0)) * 2654435761u;
                h = (h ^ (h >> 16u)) * 2246822519u;
                h = (h ^ (h >> 13u)) * 3266489917u;
                h ^= h >> 16u;
                return float(h >> 8u) / 16777215.0;
            }

            float pNoise(vec2 p) {
                vec2 i = floor(p), f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                return mix(mix(pHash(i), pHash(i + vec2(1.0, 0.0)), f.x),
                           mix(pHash(i + vec2(0.0, 1.0)), pHash(i + vec2(1.0, 1.0)), f.x), f.y);
            }

            float pFbm(vec2 p, float detail, float roughness) {
                float total = 0.0, weight = 0.5, sum = 0.0;
                for (int i = 0; i < int(clamp(detail, 1.0, 8.0)); i++) {
                    total += pNoise(p) * weight;
                    sum += weight;
                    p = p * 2.03 + 17.1;
                    weight *= roughness;
                }
                return total / max(sum, 0.0001);
            }

            float pClouds(vec2 p) {
                return pFbm(p, 4.0, 0.5);
            }

            vec4 toColor(float v) {
                return vec4(vec3(v), 1.0);
            }

            vec4 toColor(vec2 v) {
                return vec4(v, 0.0, 1.0);
            }

            vec4 toColor(vec3 v) {
                return vec4(v, 1.0);
            }

            vec4 toColor(vec4 v) {
                return v;
            }

            float pHex(vec2 p) {
                vec2 size = vec2(1.0, 1.73205);
                vec2 a = mod(p, size) - size * 0.5, b = mod(p - size * 0.5, size) - size * 0.5;
                vec2 g = abs(dot(a, a) < dot(b, b) ? a : b);
                return max(g.x, dot(g, size * 0.5)) * 2.0;
            }

            float pBolt(vec2 p, float time, float jitter, float width) {
                float offset = (pFbm(vec2(p.y * 6.0, time), 4.0, 0.55) - 0.5) * jitter * sin(clamp(p.y, 0.0, 1.0) * 3.14159);
                return width / max(abs(p.x - 0.5 - offset), 0.001);
            }

            float pCells(vec2 p, float time) {
                vec2 i = floor(p), f = fract(p);
                float best = 1.5, second = 1.5;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        vec2 cell = vec2(float(x), float(y));
                        vec2 seed = vec2(pHash(i + cell), pHash(i + cell + 31.7));
                        float d = length(cell + 0.5 + 0.4 * sin(time + 6.2832 * seed) - f);
                        if (d < best) {
                            second = best;
                            best = d;
                        } else if (d < second) {
                            second = d;
                        }
                    }
                }
                return 1.0 - clamp(second - best, 0.0, 1.0);
            }

            float pSparkles(vec2 p, float amount, float time) {
                vec2 i = floor(p), f = fract(p) - 0.5;
                float seed = pHash(i);
                if (seed > amount) return 0.0;
                vec2 offset = vec2(pHash(i + 3.1), pHash(i + 8.7)) - 0.5;
                float twinkle = 0.5 + 0.5 * sin(time + seed * 60.0);
                return smoothstep(0.25, 0.0, length(f - offset * 0.5)) * twinkle;
            }

            float pFade(vec2 p, int towards) {
                if (towards == 0) return 1.0 - p.y;
                if (towards == 1) return p.y;
                if (towards == 2) return 1.0 - p.x;
                if (towards == 3) return p.x;
                float d = length(p - 0.5) * 2.0;
                return towards == 4 ? 1.0 - d : d;
            }

            float pStar(vec2 p, float points, float size, float softness) {
                vec2 c = (p - 0.5) * 2.0;
                float ray = pow(abs(cos(atan(c.y, c.x) * floor(points) * 0.5)), 8.0);
                float reach = size * mix(0.2, 1.0, ray);
                return 1.0 - smoothstep(reach * (1.0 - softness), reach + 0.001, length(c));
            }

            vec2 pSwirl(vec2 p, float twist, float spin) {
                vec2 c = p - 0.5;
                float a = twist * (0.5 - length(c)) + spin;
                return vec2(c.x * cos(a) - c.y * sin(a), c.x * sin(a) + c.y * cos(a)) + 0.5;
            }

            vec2 pPolar(vec2 p) {
                vec2 c = p - 0.5;
                return vec2(atan(c.y, c.x) / 6.2832 + 0.5, length(c) * 2.0);
            }

            vec4 pRamp(float t, vec4 dark, vec4 middle, vec4 light) {
                t = clamp(t, 0.0, 1.0);
                return t < 0.5 ? mix(dark, middle, t * 2.0) : mix(middle, light, t * 2.0 - 1.0);
            }

            vec3 pHue(vec3 color, float shift) {
                vec3 axis = vec3(0.57735);
                float a = shift * 6.2832;
                return color * cos(a) + cross(axis, color) * sin(a) + axis * dot(axis, color) * (1.0 - cos(a));
            }

            vec2 pFlip(vec2 p) {
                return vec2(p.x, 1.0 - p.y);
            }

            vec4 pFlames(vec2 p, float time, float turbulence, float size, vec4 dark, vec4 middle, vec4 light) {
                float n = pClouds(vec2(p.x, p.y + time) * 4.0);
                vec2 bent = p + (n - 0.5) * turbulence;
                float shape = 1.0 - smoothstep(size - 0.8, size + 0.001, length(bent - 0.5) * 2.0);
                vec3 color = pRamp(shape, dark, middle, light).rgb * 1.4;
                return vec4(color, clamp(shape, 0.0, 1.0));
            }

            vec4 pElectric(vec2 p, float time, float jitter, float width, float strands, vec4 color) {
                float light = 0.0;
                for (int i = 0; i < int(clamp(strands, 1.0, 6.0)); i++) {
                    light += pBolt(p, floor(time + float(i) * 0.37) + float(i) * 13.0, jitter, width);
                }
                light *= smoothstep(0.0, 0.08, p.y) * smoothstep(0.0, 0.08, 1.0 - p.y);
                light *= 1.0 - smoothstep(0.3, 0.5, abs(p.x - 0.5));
                return vec4(color.rgb + vec3(max(light - 0.8, 0.0)), clamp(light, 0.0, 1.0) * color.a);
            }

            vec4 pVortex(vec2 p, float time, float twist, vec4 inner, vec4 outer) {
                float d = length(p - 0.5) * 2.0;
                float n = pClouds(pSwirl(p, twist, time) * 6.0);
                float mask = 1.0 - smoothstep(0.5, 0.96, d);
                float arms = smoothstep(0.3, 0.7, n);
                vec3 color = mix(inner.rgb, outer.rgb, clamp(d * 1.4, 0.0, 1.0)) * (0.6 + arms);
                return vec4(color, mask * (0.25 + 0.75 * arms));
            }

            vec4 pShield(vec2 p, float scale, float time, vec4 color) {
                float edge = smoothstep(0.8, 0.98, pHex(p * scale));
                float d = length(p - 0.5) * 2.0;
                float rim = smoothstep(0.55, 0.97, d) * (1.0 - smoothstep(0.97, 1.0, d));
                float pulse = 0.6 + 0.4 * sin(time - d * 8.0);
                float light = (edge * (0.25 + d * d) * pulse + rim) * (1.0 - step(1.0, d));
                return vec4(color.rgb, clamp(light, 0.0, 1.0) * color.a);
            }

            vec4 pRays(vec2 p, float count, float time, vec4 color) {
                vec2 c = p - 0.5;
                float a = atan(c.y, c.x) / 6.2832 + 0.5, n = floor(count);
                float wave = pNoise(vec2(fract(a + time * 0.05) * n * 2.0, time));
                float fall = 1.0 - smoothstep(0.0, 1.0, length(c) * 2.0);
                return vec4(color.rgb, clamp(pow(wave, 3.0) * fall * 3.0 + pow(fall, 6.0), 0.0, 1.0) * color.a);
            }

            vec4 pDissolve(vec4 image, float noise, float amount, vec4 edge, float width) {
                float left = noise * 0.98 + 0.01 - clamp(amount, 0.0, 1.0);
                if (left < 0.0) return vec4(image.rgb, 0.0);
                float burn = amount > 0.001 ? 1.0 - smoothstep(0.0, width + 0.001, left) : 0.0;
                return vec4(mix(image.rgb, edge.rgb * 1.5, burn), image.a);
            }

            vec4 pMath(vec4 v, int function) {
                if (function == 0) return sin(v);
                if (function == 1) return cos(v);
                if (function == 2) return abs(v);
                if (function == 3) return floor(v);
                if (function == 4) return fract(v);
                if (function == 5) return sqrt(max(v, vec4(0.0)));
                if (function == 6) return -v;
                return floor(v + 0.5);
            }

            vec4 pZoomBlur(vec2 p, float amount) {
                vec3 total = vec3(0.0);
                for (int i = 0; i < 16; i++) {
                    float s = 1.0 - amount * float(i) / 16.0;
                    total += texture(Scene, pFlip((p - 0.5) * s + 0.5)).rgb;
                }
                return vec4(total / 16.0, 1.0);
            }

            vec4 pBlur(vec2 p, float amount) {
                vec3 total = texture(Scene, pFlip(p)).rgb;
                for (int i = 0; i < 24; i++) {
                    float a = float(i) * 2.39996, r = sqrt((float(i) + 0.5) / 24.0) * amount;
                    total += texture(Scene, pFlip(p + vec2(cos(a), sin(a)) * r)).rgb;
                }
                return vec4(total / 25.0, 1.0);
            }
            
            vec3 pViewPoint(vec2 p) {
                float depth = texture(WorldDepth, pFlip(p)).r;
                vec4 v = InvViewProj * vec4(p.x * 2.0 - 1.0, (1.0 - p.y) * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
                return v.xyz / v.w;
            }

            float pDistance(vec2 p) {
                return length(pViewPoint(p));
            }

            float pOutline(vec2 p, float width) {
                vec2 px = width / vec2(textureSize(WorldDepth, 0));
                float d = pDistance(p);
                float around = pDistance(p + vec2(px.x, 0.0)) + pDistance(p - vec2(px.x, 0.0))
                        + pDistance(p + vec2(0.0, px.y)) + pDistance(p - vec2(0.0, px.y));
                return smoothstep(0.02, 0.08, abs(around - 4.0 * d) / max(d, 0.1));
            }
            """;

    /** Remembers the slots of the parameter blocks */
    private static void parameter(ShaderGraph.Node node, int slot, List<Param> params) {
        NodeType.Input name = node.type().input("name");
        if (name != null && name.type() == NodeType.Type.NAME) params.add(new Param(node.choice(name), slot));
    }
}
