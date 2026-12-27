package com.furiusmax.prismengine.core.shader;

import java.util.HashMap;
import java.util.Map;

/**
 * Values driven from code, read by the parameter blocks of every shader
 * <p>
 * This is the entry point for mods: {@code ShaderParams.set("power", 0.8f)}. Unset names use the value of the block
 */
public final class ShaderParams {
    private static final Map<String, float[]> VALUES = new HashMap<>();

    private ShaderParams() {}

    public static void set(String name, float value) {
        VALUES.put(name, new float[] {value, 0, 0, 0});
    }

    public static void set(String name, float red, float green, float blue, float alpha) {
        VALUES.put(name, new float[] {red, green, blue, alpha});
    }

    public static void reset(String name) {
        VALUES.remove(name);
    }

    public static void clear() {
        VALUES.clear();
    }

    /**
     * @param values packed uniform array of a program
     * @return the array with the parameters set by code, the original one when there are none
     */
    public static float[] apply(GlslCompiler.Program program) {
        float[] out = program.values();
        for (GlslCompiler.Param param : program.params()) {
            float[] value = VALUES.get(param.name());
            if (value == null) continue;
            if (out == program.values()) out = out.clone();
            System.arraycopy(value, 0, out, param.slot() * 4, 4);
        }
        return out;
    }
}
