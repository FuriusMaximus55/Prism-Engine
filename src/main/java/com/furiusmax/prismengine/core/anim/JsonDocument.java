package com.furiusmax.prismengine.core.anim;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * A file being edited: every change is validated as a whole and can be undone
 */
public final class JsonDocument {
    private static final int HISTORY = 100;

    private final Consumer<String> validator;
    private final Deque<JsonObject> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private JsonObject root;
    private String group, error = "";

    /**
     * @param text initial content
     * @param validator throws {@link IllegalArgumentException} on content that is not acceptable
     * @throws IllegalArgumentException if the initial content is not valid
     */
    public JsonDocument(String text, Consumer<String> validator) {
        this.validator = validator;
        validator.accept(text);
        root = JsonParser.parseString(text).getAsJsonObject();
    }

    /** @return the content, only to be changed through {@link #edit} */
    public JsonObject root() {
        return root;
    }

    public String text() {
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** @return how many steps can be undone */
    public int steps() {
        return undo.size();
    }

    /** @return why the last edit was rejected, empty if it was not */
    public String error() {
        return error;
    }

    /**
     * @param group edits of the same group in a row, such as one drag, undo in a single step
     * @param change applied to a copy, kept only if the result is valid
     * @return whether it was kept
     */
    public boolean edit(String group, Consumer<JsonObject> change) {
        JsonObject next = root.deepCopy();
        try {
            change.accept(next);
            validator.accept(next.toString());
        } catch (RuntimeException e) {
            error = String.valueOf(e.getMessage());
            return false;
        }
        error = "";
        if (next.equals(root)) return false;
        if (group == null || !group.equals(this.group)) {
            undo.push(root);
            if (undo.size() > HISTORY) undo.removeLast();
        }
        this.group = group;
        redo.clear();
        root = next;
        return true;
    }

    /** Ends the current group, the next edit is a step of its own */
    public void commit() {
        group = null;
    }

    public void undo() {
        if (undo.isEmpty()) return;
        redo.push(root);
        root = undo.pop();
        group = null;
        error = "";
    }

    public void redo() {
        if (redo.isEmpty()) return;
        undo.push(root);
        root = redo.pop();
        group = null;
        error = "";
    }
}
