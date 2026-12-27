package com.furiusmax.prismengine.core;

import com.google.gson.*;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * Editable JSON document with undo history
 * <p>
 * The tree is the source of truth and every change is validated, so it can never reach an invalid state
 */
public abstract class JsonDocument {
    private static final int HISTORY = 100;

    private final Consumer<String> validator;
    private JsonObject root;
    private final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private String error = "";
    private String lastGroup;

    /**
     * @param validator throws {@link IllegalArgumentException} when given an invalid file
     */
    protected JsonDocument(String json, Consumer<String> validator) {
        validator.accept(json);
        this.validator = validator;
        root = JsonParser.parseString(json).getAsJsonObject();
    }

    public JsonObject root() {
        return root;
    }

    /**
     * @return why the last change was rejected, empty if it was accepted
     */
    public String error() {
        return error;
    }

    /**
     * @param group changes sharing a group collapse into one undo step, {@code null} to never collapse
     * @return whether the resulting document is valid and the change was applied
     */
    protected boolean change(String group, Consumer<JsonObject> change) {
        JsonObject copy = root.deepCopy();
        try {
            change.accept(copy);
            validator.accept(copy.toString());
        } catch (RuntimeException e) {
            error = e.getMessage();
            return false;
        }
        error = "";
        if (copy.equals(root)) return true;
        // Consecutive changes of the same value, such as a drag, collapse into one step
        if (group == null || !group.equals(lastGroup)) {
            undo.push(root.toString());
            if (undo.size() > HISTORY) undo.removeLast();
        }
        lastGroup = group;
        redo.clear();
        root = copy;
        return true;
    }

    public void undo() {
        restore(undo, redo);
    }

    public void redo() {
        restore(redo, undo);
    }

    /**
     * Ends the current drag, the next change gets its own undo step
     */
    public void commit() {
        lastGroup = null;
    }

    private void restore(Deque<String> from, Deque<String> to) {
        if (from.isEmpty()) return;
        to.push(root.toString());
        root = JsonParser.parseString(from.pop()).getAsJsonObject();
        lastGroup = null;
        error = "";
    }

    /**
     * @return the document formatted for humans, with value arrays kept on one line
     */
    public String text() {
        StringBuilder out = new StringBuilder();
        write(out, root, "");
        return out.append('\n').toString();
    }

    private static void write(StringBuilder out, JsonElement element, String indent) {
        String inner = indent + "  ";
        if (element.isJsonObject()) {
            out.append('{');
            String separator = "\n";
            for (var entry : element.getAsJsonObject().entrySet()) {
                out.append(separator).append(inner).append(new JsonPrimitive(entry.getKey())).append(": ");
                write(out, entry.getValue(), inner);
                separator = ",\n";
            }
            out.append('\n').append(indent).append('}');
        } else if (element.isJsonArray() && !element.getAsJsonArray().isEmpty()
                && element.getAsJsonArray().get(0).isJsonObject()) {
            out.append('[');
            String separator = "\n";
            for (JsonElement child : element.getAsJsonArray()) {
                out.append(separator).append(inner);
                write(out, child, inner);
                separator = ",\n";
            }
            out.append('\n').append(indent).append(']');
        } else {
            out.append(element);
        }
    }
}
