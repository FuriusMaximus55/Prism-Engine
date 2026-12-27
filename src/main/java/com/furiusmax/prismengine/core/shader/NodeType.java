package com.furiusmax.prismengine.core.shader;

import java.util.List;

/**
 * One kind of block of the shader graph
 *
 * @param id name used in the file
 * @param title name shown to the user, in plain words
 * @param category group in the node library
 * @param help one line explaining what it does
 * @param scope where the node can be used
 * @param inputs configurable values, each may also receive a wire
 * @param code GLSL expression of type {@code vec4}, inputs written as {@code {name}}
 */
public record NodeType(String id, String title, String category, String help, Scope scope, List<Input> inputs,
                       String code) {

    public enum Scope {
        ANY, MATERIAL, SCREEN;

        public boolean allows(ShaderGraph.Kind kind) {
            return this == ANY || name().equals(kind.name());
        }
    }

    /**
     * {@code NUMBER} and {@code COLOR} are editable on the node, {@code COORDS} and {@code SOURCE} fall back to
     * an expression, {@code CHOICE}, {@code TEXTURE} and {@code CODE} change the generated code and cannot be wired
     */
    public enum Type { NUMBER, COLOR, COORDS, SOURCE, CHOICE, TEXTURE, CODE, NAME }

    /**
     * @param def default of a number, or default color as {@code #RRGGBB}
     * @param min lower end of the drag range of a number
     * @param max upper end of the drag range of a number
     * @param options values of a choice, or the fallback expression of coordinates and sources
     * @param advanced only shown when the node is expanded or the editor is in advanced mode
     */
    public record Input(String name, String label, Type type, String def, float min, float max, List<String> options,
                        boolean advanced) {
        Input(String name, String label, Type type, String def, float min, float max, List<String> options) {
            this(name, label, type, def, min, max, options, false);
        }

        Input hidden() {
            return new Input(name, label, type, def, min, max, options, true);
        }

        public boolean linkable() {
            return type != Type.CHOICE && type != Type.TEXTURE && type != Type.CODE && type != Type.NAME;
        }
    }

    /** @return whether the block is only listed in advanced mode */
    public boolean advanced() {
        return category.equals("Math") || category.equals("Code");
    }

    public Input input(String name) {
        for (Input input : inputs) if (input.name().equals(name)) return input;
        return null;
    }
}
