package com.furiusmax.prismengine.core.shader;

import com.google.gson.*;
import java.util.*;

/**
 * Parsed {@code .prismshader} file
 *
 * @param kind what the shader is applied to
 * @param nodes blocks by id, in file order
 * @param output id of the result node
 * @param groups reusable blocks defined by this file, by name
 */
public record ShaderGraph(Kind kind, Map<String, Node> nodes, String output, Map<String, Group> groups) {

    public enum Kind { MATERIAL, SCREEN }

    public static final int MAX_NODES = 96, MAX_TEXTURES = 4, MAX_CODE = 4000, MAX_EXPANDED = 256;
    public static final String GROUP = "group:";

    /** One exposed input of a group, forwarded to an input of one of its nodes */
    public record Exposed(String name, String node, String input) {}

    /**
     * @param type how the group looks as a block
     * @param nodes blocks inside
     * @param output id of the inner node whose result the group gives
     * @param exposed inputs forwarded to the inner nodes
     */
    public record Group(NodeType type, Map<String, Node> nodes, String output, List<Exposed> exposed) {}

    /**
     * @param x canvas position of the node
     * @param y canvas position of the node
     * @param values numbers as {@code {v}}, colors as {@code {r, g, b, a}}
     * @param choices selected option or texture of the inputs that are not numbers
     * @param links source node id of every wired input
     */
    public record Node(String id, NodeType type, float x, float y, Map<String, float[]> values,
                       Map<String, String> choices, Map<String, String> links) {

        /** @return the value of a number or color input, falling back to the default of its type */
        public float[] value(NodeType.Input input) {
            float[] value = values.get(input.name());
            if (value != null) return value;
            return input.type() == NodeType.Type.COLOR ? color(input.def()) : new float[] {Float.parseFloat(input.def())};
        }

        public String choice(NodeType.Input input) {
            return choices.getOrDefault(input.name(), input.def());
        }
    }

    /**
     * @param json content of a {@code .prismshader} file
     * @throws IllegalArgumentException describing the first problem found
     */
    public static ShaderGraph parse(String json) {
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("not a JSON object: " + e.getMessage());
        }
        for (String key : root.keySet()) {
            if (!Set.of("format", "kind", "nodes", "groups").contains(key)) throw fail(key, "unknown field");
        }
        if (!root.has("format") || !root.get("format").getAsString().equals("1")) throw fail("format", "must be 1");
        Kind kind = switch (root.has("kind") ? root.get("kind").getAsString() : "") {
            case "material" -> Kind.MATERIAL;
            case "screen" -> Kind.SCREEN;
            default -> throw fail("kind", "must be material or screen");
        };
        if (!root.has("nodes") || !root.get("nodes").isJsonObject()) throw fail("nodes", "must be an object");
        JsonObject all = root.getAsJsonObject("nodes");
        if (all.size() > MAX_NODES) throw fail("nodes", "up to " + MAX_NODES + " nodes");

        Map<String, Group> groups = new LinkedHashMap<>();
        if (root.has("groups")) {
            if (!root.get("groups").isJsonObject()) throw fail("groups", "must be an object");
            for (var entry : root.getAsJsonObject("groups").entrySet()) {
                groups.put(entry.getKey(), group(entry.getKey(), entry.getValue(), kind));
            }
        }

        Map<String, Node> nodes = new LinkedHashMap<>();
        String output = null;
        Set<String> textures = new HashSet<>();
        for (var entry : all.entrySet()) {
            Node node = node(entry.getKey(), entry.getValue(), kind, groups);
            nodes.put(node.id(), node);
            if (node.type().category().equals("Output")) {
                if (output != null) throw fail(node.id(), "only one result node is allowed");
                output = node.id();
            }
            for (NodeType.Input input : node.type().inputs()) {
                if (input.type() == NodeType.Type.TEXTURE) textures.add(node.choice(input));
            }
        }
        if (output == null) throw fail("nodes", "needs a " + kind.name().toLowerCase(Locale.ROOT) + "_output node");
        if (textures.size() > MAX_TEXTURES) throw fail("nodes", "up to " + MAX_TEXTURES + " different images");

        for (Node node : nodes.values()) {
            for (var link : node.links().entrySet()) {
                if (!nodes.containsKey(link.getValue())) throw fail(node.id() + "." + link.getKey(), "no node " + link.getValue());
                if (link.getValue().equals(output)) throw fail(node.id(), "the result node cannot feed others");
            }
        }
        Set<String> done = new HashSet<>();
        for (String id : nodes.keySet()) visit(nodes, id, done, new HashSet<>());
                ShaderGraph graph = new ShaderGraph(kind, nodes, output, groups);
        if (graph.expanded().nodes().size() > MAX_EXPANDED) throw fail("nodes", "too many blocks once groups are opened");
        return graph;
    }

    /**
     * Parses the definition of a reusable block
     *
     * @throws IllegalArgumentException describing the first problem found
     */
    private static Group group(String name, JsonElement element, Kind kind) {
        String path = "groups." + name;
        if (!name.matches("[a-z0-9_]+")) throw fail(path, "group names use lowercase letters, digits and _");
        if (!element.isJsonObject()) throw fail(path, "must be an object");
        JsonObject o = element.getAsJsonObject();
        if (!o.has("nodes") || !o.get("nodes").isJsonObject() || !o.has("output")) throw fail(path, "needs nodes and output");
        Map<String, Node> inner = new LinkedHashMap<>();
        for (var entry : o.getAsJsonObject("nodes").entrySet()) {
            Node node = node(entry.getKey(), entry.getValue(), kind, Map.of());
            if (node.type().category().equals("Output")) throw fail(path, "a group cannot hold the result node");
            inner.put(node.id(), node);
        }
        String output = o.get("output").getAsString();
        if (!inner.containsKey(output)) throw fail(path, "no node " + output);
        for (Node node : inner.values()) {
            for (String from : node.links().values()) if (!inner.containsKey(from)) throw fail(path, "no node " + from);
        }
        Set<String> done = new HashSet<>();
        for (String id : inner.keySet()) visit(inner, id, done, new HashSet<>());

        List<Exposed> exposed = new ArrayList<>();
        List<NodeType.Input> inputs = new ArrayList<>();
        for (JsonElement item : o.has("inputs") ? o.getAsJsonArray("inputs") : new JsonArray()) {
            JsonObject in = item.getAsJsonObject();
            String key = in.get("name").getAsString(), target = in.get("node").getAsString();
            Node node = inner.get(target);
            NodeType.Input input = node == null ? null : node.type().input(in.get("input").getAsString());
            if (input == null) throw fail(path + "." + key, "points to a missing input");
            String def = input.def();
            float[] value = node.values().get(input.name());
            if (value != null) {
                def = input.type() == NodeType.Type.COLOR
                        ? String.format(Locale.ROOT, "#%02X%02X%02X", Math.round(value[0] * 255),
                                Math.round(value[1] * 255), Math.round(value[2] * 255))
                        : Float.toString(value[0]);
            } else if (node.choices().containsKey(input.name())) {
                def = node.choices().get(input.name());
            }
            String label = in.has("label") ? in.get("label").getAsString() : input.label();
            boolean advanced = in.has("advanced") && in.get("advanced").getAsBoolean();
            inputs.add(new NodeType.Input(key, label, input.type(), def, input.min(), input.max(), input.options(), advanced));
            exposed.add(new Exposed(key, target, input.name()));
        }
        NodeType type = new NodeType(GROUP + name, name, "Groups", "Your own block", NodeType.Scope.ANY, inputs, "");
        return new Group(type, inner, output, exposed);
    }

    /**
     * @return the same graph with every group replaced by its blocks, the output of a group keeps its id
     */
    public ShaderGraph expanded() {
        if (nodes.values().stream().noneMatch(n -> n.type().id().startsWith(GROUP))) return this;
        Map<String, Node> flat = new LinkedHashMap<>();
        for (Node outer : nodes.values()) {
            if (!outer.type().id().startsWith(GROUP)) {
                flat.put(outer.id(), outer);
                continue;
            }
            Group group = groups.get(outer.type().id().substring(GROUP.length()));
            for (Node node : group.nodes().values()) {
                Map<String, float[]> values = new LinkedHashMap<>(node.values());
                Map<String, String> choices = new LinkedHashMap<>(node.choices()), links = new LinkedHashMap<>();
                node.links().forEach((key, from) -> links.put(key, innerId(outer, group, from)));
                for (Exposed e : group.exposed()) {
                    if (!e.node().equals(node.id())) continue;
                    if (outer.links().containsKey(e.name())) links.put(e.input(), outer.links().get(e.name()));
                    if (outer.values().containsKey(e.name())) values.put(e.input(), outer.values().get(e.name()));
                    if (outer.choices().containsKey(e.name())) choices.put(e.input(), outer.choices().get(e.name()));
                }
                String id = innerId(outer, group, node.id());
                flat.put(id, new Node(id, node.type(), outer.x(), outer.y(), values, choices, links));
            }
        }
        return new ShaderGraph(kind, flat, output, groups);
    }

    private static String innerId(Node outer, Group group, String inner) {
        return inner.equals(group.output()) ? outer.id() : outer.id() + "__" + inner;
    }

    private static void visit(Map<String, Node> nodes, String id, Set<String> done, Set<String> path) {
        if (done.contains(id)) return;
        if (!path.add(id)) throw fail(id, "wires form a loop");
        for (String from : nodes.get(id).links().values()) visit(nodes, from, done, path);
        path.remove(id);
        done.add(id);
    }

    private static Node node(String id, JsonElement element, Kind kind, Map<String, Group> groups) {
        if (!id.matches("[A-Za-z0-9_]+")) throw fail(id, "node ids use letters, digits and _");
        if (!element.isJsonObject()) throw fail(id, "must be an object");
        JsonObject o = element.getAsJsonObject();
        String typeName = o.has("type") ? o.get("type").getAsString() : "";
        Group used = typeName.startsWith(GROUP) ? groups.get(typeName.substring(GROUP.length())) : null;
        NodeType type = used != null ? used.type() : NodeTypes.get(typeName);
        if (type == null) throw fail(id, "unknown node type");
        if (!type.scope().allows(kind)) throw fail(id, type.id() + " cannot be used in this kind of shader");

        float x = 0, y = 0;
        Map<String, float[]> values = new LinkedHashMap<>();
        Map<String, String> choices = new LinkedHashMap<>(), links = new LinkedHashMap<>();
        for (var entry : o.entrySet()) {
            String key = entry.getKey(), path = id + "." + key;
            JsonElement v = entry.getValue();
            if (key.equals("type")) continue;
            if (key.equals("at")) {
                if (!v.isJsonArray() || v.getAsJsonArray().size() != 2) throw fail(path, "use [x, y]");
                x = v.getAsJsonArray().get(0).getAsFloat();
                y = v.getAsJsonArray().get(1).getAsFloat();
                continue;
            }
            NodeType.Input input = type.input(key);
            if (input == null) throw fail(path, "unknown input");
            boolean string = v.isJsonPrimitive() && v.getAsJsonPrimitive().isString();
            if (string && v.getAsString().startsWith("@")) {
                if (!input.linkable()) throw fail(path, "this input cannot be wired");
                links.put(key, v.getAsString().substring(1));
                continue;
            }
            switch (input.type()) {
                case NUMBER -> {
                    if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) throw fail(path, "must be a number or \"@node\"");
                    values.put(key, new float[] {v.getAsFloat()});
                }
                case COLOR -> {
                    if (!string || !v.getAsString().matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                        throw fail(path, "must be #RRGGBB, #RRGGBBAA or \"@node\"");
                    }
                    values.put(key, color(v.getAsString()));
                }
                case CHOICE -> {
                    if (!string || !input.options().contains(v.getAsString())) throw fail(path, "must be one of " + input.options());
                    choices.put(key, v.getAsString());
                }
                case TEXTURE -> {
                    if (!string || !v.getAsString().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw fail(path, "use \"modid:name\"");
                    choices.put(key, v.getAsString());
                }
                case CODE -> {
                    if (!string || v.getAsString().length() > MAX_CODE) throw fail(path, "must be a text of up to " + MAX_CODE);
                    choices.put(key, v.getAsString());
                }
                case NAME -> {
                    if (!string || !v.getAsString().matches("[A-Za-z0-9_.]{1,32}")) throw fail(path, "use letters, digits, _ and .");
                    choices.put(key, v.getAsString());
                }
                default -> throw fail(path, "only accepts \"@node\"");
            }
        }
        return new Node(id, type, x, y, values, choices, links);
    }

    static float[] color(String text) {
        float[] out = {1, 1, 1, 1};
        for (int i = 0; i < (text.length() - 1) / 2; i++) {
            out[i] = Integer.parseInt(text.substring(1 + i * 2, 3 + i * 2), 16) / 255f;
        }
        return out;
    }

    private static IllegalArgumentException fail(String path, String message) {
        return new IllegalArgumentException(path + ": " + message);
    }
}
