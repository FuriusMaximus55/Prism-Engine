package com.furiusmax.prismengine.core.shader;

import com.furiusmax.prismengine.core.EditorDocument;
import com.furiusmax.prismengine.core.JsonDocument;
import com.google.gson.*;
import java.util.*;

/**
 * Editable shader graph with undo history
 */
public final class ShaderDocument extends JsonDocument {
    public ShaderDocument(String json) {
        super(json, ShaderGraph::parse);
    }

    /** @return the starting point of a new shader, already showing something */
    public static ShaderDocument blank(ShaderGraph.Kind kind) {
        String nodes = kind == ShaderGraph.Kind.MATERIAL
                ? "\"circle\":{\"type\":\"circle\",\"at\":[0,0]},"
                        + "\"result\":{\"type\":\"material_output\",\"shape\":\"@circle\",\"at\":[170,0]}"
                : "\"view\":{\"type\":\"view\",\"at\":[0,0]},"
                        + "\"result\":{\"type\":\"screen_output\",\"image\":\"@view\",\"at\":[170,0]}";
        return new ShaderDocument("{\"format\":1,\"kind\":\"" + kind.name().toLowerCase() + "\",\"nodes\":{" + nodes + "}}");
    }

    public ShaderGraph graph() {
        return ShaderGraph.parse(root().toString());
    }

    private static JsonObject node(JsonObject root, String id) {
        return root.getAsJsonObject("nodes").getAsJsonObject(id);
    }

    private static JsonArray point(float x, float y) {
        JsonArray array = new JsonArray();
        array.add(Math.round(x));
        array.add(Math.round(y));
        return array;
    }

    private String freeId(String type) {
        JsonObject nodes = root().getAsJsonObject("nodes");
        int n = 1;
        String id = type;
        while (nodes.has(id)) id = type + "_" + ++n;
        return id;
    }

    private static JsonObject groups(JsonObject root) {
        if (!root.has("groups")) root.add("groups", new JsonObject());
        return root.getAsJsonObject("groups");
    }

    private static boolean wires(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().startsWith("@");
    }

    /** Drops the definitions no node uses anymore */
    private static void prune(JsonObject root) {
        if (!root.has("groups")) return;
        Set<String> used = new HashSet<>();
        for (var entry : root.getAsJsonObject("nodes").entrySet()) {
            used.add(entry.getValue().getAsJsonObject().get("type").getAsString());
        }
        root.getAsJsonObject("groups").keySet().removeIf(name -> !used.contains(ShaderGraph.GROUP + name));
        if (root.getAsJsonObject("groups").size() == 0) root.remove("groups");
    }

    /**
     * Turns the selected nodes into one reusable block
     *
     * @return the id of the block, {@code null} with {@link #error()} explaining why
     */
    public String group(Set<String> ids, String name) {
        String id = freeId(name);
        boolean done = change(null, root -> {
            JsonObject nodes = root.getAsJsonObject("nodes");
            if (groups(root).has(name)) throw new IllegalArgumentException("there is already a group " + name);
            for (String selected : ids) {
                String type = nodes.getAsJsonObject(selected).get("type").getAsString();
                if (type.startsWith(ShaderGraph.GROUP)) throw new IllegalArgumentException("groups cannot be nested");
                if (type.endsWith("_output")) throw new IllegalArgumentException("the result node cannot be grouped");
            }
            // The block gives the value of the one node the rest of the graph reads
            Set<String> read = new LinkedHashSet<>(), readInside = new HashSet<>();
            for (var entry : nodes.entrySet()) {
                for (var value : entry.getValue().getAsJsonObject().entrySet()) {
                    if (!wires(value.getValue())) continue;
                    String from = value.getValue().getAsString().substring(1);
                    if (!ids.contains(from)) continue;
                    (ids.contains(entry.getKey()) ? readInside : read).add(from);
                }
            }
            if (read.isEmpty()) ids.stream().filter(n -> !readInside.contains(n)).forEach(read::add);
            if (read.size() != 1) throw new IllegalArgumentException("the selection must have a single result");
            String output = read.iterator().next();

            JsonObject inner = new JsonObject(), block = new JsonObject();
            JsonArray inputs = new JsonArray();
            block.addProperty("type", ShaderGraph.GROUP + name);
            block.add("at", nodes.getAsJsonObject(output).get("at") == null ? point(0, 0)
                    : nodes.getAsJsonObject(output).get("at").deepCopy());
            ShaderGraph graph = ShaderGraph.parse(root.toString());
            for (String selected : ids) {
                JsonObject copy = nodes.getAsJsonObject(selected).deepCopy();
                NodeType type = graph.nodes().get(selected).type();
                for (var value : new ArrayList<>(copy.entrySet())) {
                    NodeType.Input input = type.input(value.getKey());
                    if (input == null) continue;
                    boolean outside = wires(value.getValue()) && !ids.contains(value.getValue().getAsString().substring(1));
                    boolean tweak = !wires(value.getValue())
                            && (input.type() == NodeType.Type.NUMBER || input.type() == NodeType.Type.COLOR);
                    if (!outside && !tweak) continue;
                    JsonObject exposed = new JsonObject();
                    String key = "in_" + (inputs.size() + 1);
                    exposed.addProperty("name", key);
                    exposed.addProperty("label", input.label());
                    exposed.addProperty("node", selected);
                    exposed.addProperty("input", input.name());
                    exposed.addProperty("advanced", tweak);
                    inputs.add(exposed);
                    if (outside) {
                        block.add(key, value.getValue());
                        copy.remove(value.getKey());
                    }
                }
                inner.add(selected, copy);
            }
            ids.forEach(nodes::remove);
            for (var entry : nodes.entrySet()) redirect(entry.getValue().getAsJsonObject(), "@" + output, "@" + id);
            nodes.add(id, block);
            JsonObject definition = new JsonObject();
            definition.addProperty("output", output);
            definition.add("inputs", inputs);
            definition.add("nodes", inner);
            groups(root).add(name, definition);
        });
        return done ? id : null;
    }

    private static void redirect(JsonObject node, String from, String to) {
        for (var value : new ArrayList<>(node.entrySet())) {
            if (wires(value.getValue()) && value.getValue().getAsString().equals(from)) node.addProperty(value.getKey(), to);
        }
    }

    /** Puts the blocks of a group back on the canvas */
    public boolean ungroup(String id) {
        return change(null, root -> {
            JsonObject nodes = root.getAsJsonObject("nodes"), block = nodes.getAsJsonObject(id);
            String name = block.get("type").getAsString().substring(ShaderGraph.GROUP.length());
            JsonObject definition = groups(root).getAsJsonObject(name);
            JsonObject inner = definition.getAsJsonObject("nodes");
            nodes.remove(id);
            Map<String, String> renamed = new HashMap<>();
            for (String old : inner.keySet()) {
                String next = old;
                for (int n = 2; nodes.has(next) || renamed.containsValue(next); n++) next = old + "_" + n;
                renamed.put(old, next);
            }
            String output = definition.get("output").getAsString();
            JsonArray anchor = inner.getAsJsonObject(output).getAsJsonArray("at"), at = block.getAsJsonArray("at");
            for (var entry : inner.entrySet()) {
                JsonObject copy = entry.getValue().getAsJsonObject().deepCopy();
                for (var value : new ArrayList<>(copy.entrySet())) {
                    if (wires(value.getValue())) {
                        copy.addProperty(value.getKey(), "@" + renamed.get(value.getValue().getAsString().substring(1)));
                    }
                }
                for (JsonElement item : definition.getAsJsonArray("inputs")) {
                    JsonObject exposed = item.getAsJsonObject();
                    JsonElement outer = block.get(exposed.get("name").getAsString());
                    if (outer != null && exposed.get("node").getAsString().equals(entry.getKey())) {
                        copy.add(exposed.get("input").getAsString(), outer.deepCopy());
                    }
                }
                if (anchor != null && at != null && copy.has("at")) {
                    JsonArray own = copy.getAsJsonArray("at");
                    copy.add("at", point(at.get(0).getAsFloat() + own.get(0).getAsFloat() - anchor.get(0).getAsFloat(),
                            at.get(1).getAsFloat() + own.get(1).getAsFloat() - anchor.get(1).getAsFloat()));
                }
                nodes.add(renamed.get(entry.getKey()), copy);
            }
            for (var entry : nodes.entrySet()) {
                redirect(entry.getValue().getAsJsonObject(), "@" + id, "@" + renamed.get(output));
            }
            prune(root);
        });
    }

    /**
     * Places a saved group on the canvas, its definition travels with the shader
     *
     * @return the id of the block, {@code null} if it does not fit this graph
     */
    public String insertGroup(String name, JsonObject definition, float x, float y) {
        String id = freeId(name);
        boolean done = change(null, root -> {
            if (!groups(root).has(name)) groups(root).add(name, definition.deepCopy());
            JsonObject block = new JsonObject();
            block.addProperty("type", ShaderGraph.GROUP + name);
            block.add("at", point(x, y));
            root.getAsJsonObject("nodes").add(id, block);
        });
        return done ? id : null;
    }

    /** @return the definition of a group of this shader, {@code null} if there is none */
    public JsonObject definition(String name) {
        return root().has("groups") ? root().getAsJsonObject("groups").getAsJsonObject(name) : null;
    }

    public boolean renameGroup(String old, String name) {
        return change(null, root -> {
            JsonObject groups = groups(root);
            if (groups.has(name)) throw new IllegalArgumentException("there is already a group " + name);
            groups.add(name, groups.remove(old));
            for (var entry : root.getAsJsonObject("nodes").entrySet()) {
                JsonObject node = entry.getValue().getAsJsonObject();
                if (node.get("type").getAsString().equals(ShaderGraph.GROUP + old)) {
                    node.addProperty("type", ShaderGraph.GROUP + name);
                }
            }
        });
    }

    /** Moves several nodes as one undo step */
    public boolean move(Map<String, float[]> positions) {
        return change("move" + positions.keySet(), root -> positions.forEach(
                (id, p) -> node(root, id).add("at", point(p[0], p[1]))));
    }

    /** @return the id of the new node, {@code null} if it could not be added */
    public String add(String type, float x, float y) {
        String id = freeId(type);
        boolean added = change(null, root -> {
            JsonObject node = new JsonObject();
            node.addProperty("type", type);
            node.add("at", point(x, y));
            root.getAsJsonObject("nodes").add(id, node);
        });
        return added ? id : null;
    }

    /** @return the id of the copy, {@code null} if it could not be made */
    public String duplicate(String source) {
        JsonObject original = node(root(), source);
        String id = freeId(original.get("type").getAsString());
        boolean added = change(null, root -> {
            JsonObject copy = original.deepCopy();
            JsonArray at = copy.getAsJsonArray("at");
            float x = at == null ? 0 : at.get(0).getAsFloat(), y = at == null ? 0 : at.get(1).getAsFloat();
            copy.add("at", point(x + 20, y + 20));
            root.getAsJsonObject("nodes").add(id, copy);
        });
        return added ? id : null;
    }

    /** Removes a node along with the wires leaving it */
    public boolean remove(String id) {
        return remove(Set.of(id));
    }

    public boolean remove(Set<String> ids) {
        return change(null, root -> {
            JsonObject nodes = root.getAsJsonObject("nodes");
            ids.forEach(nodes::remove);
            for (var entry : nodes.entrySet()) {
                JsonObject node = entry.getValue().getAsJsonObject();
                List<String> wired = new ArrayList<>();
                for (var value : node.entrySet()) {
                    if (wires(value.getValue()) && ids.contains(value.getValue().getAsString().substring(1))) {
                        wired.add(value.getKey());
                    }
                }
                wired.forEach(node::remove);
            }
            prune(root);
        });
    }

    /** Wires the output of {@code from} into an input, rejected if it would form a loop */
    public boolean link(String from, String to, String input) {
        return change(null, root -> node(root, to).addProperty(input, "@" + from));
    }

    public boolean unlink(String node, String input) {
        return change(null, root -> node(root, node).remove(input));
    }

    public boolean move(String id, float x, float y) {
        return change("move" + id, root -> node(root, id).add("at", point(x, y)));
    }

    public boolean setNumber(String id, String input, double value) {
        return change(id + input, root -> node(root, id).add(input, EditorDocument.number(value)));
    }

    public boolean setText(String id, String input, String value) {
        return change(id + input, root -> node(root, id).addProperty(input, value));
    }
}
