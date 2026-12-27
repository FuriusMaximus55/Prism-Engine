package com.furiusmax.prismengine.client.shader;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;

/**
 * Asks Iris whether a shaderpack is on, without depending on it to compile
 * <p>
 * A shaderpack replaces the way the world is drawn, so with one active the effects are drawn after it
 * has finished, straight onto the final image
 */
public final class IrisCompat {
    private static final Object API;
    private static final Method PACK, SHADOW;

    static {
        Object api = null;
        Method pack = null, shadow = null;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = type.getMethod("getInstance").invoke(null);
            pack = type.getMethod("isShaderPackInUse");
            shadow = type.getMethod("isRenderingShadowPass");
        } catch (ClassNotFoundException e) {
            // Iris is not installed
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().error("Cannot use the Iris API: {}", e.getMessage());
            api = null;
        }
        API = api;
        PACK = pack;
        SHADOW = shadow;
    }

    private IrisCompat() {}

    public static boolean shaderPack() {
        return ask(PACK);
    }

    /** @return whether the world is being drawn from the sun to cast shadows */
    public static boolean shadowPass() {
        return ask(SHADOW);
    }

    private static boolean ask(Method method) {
        if (API == null || method == null) return false;
        try {
            return (boolean) method.invoke(API);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
