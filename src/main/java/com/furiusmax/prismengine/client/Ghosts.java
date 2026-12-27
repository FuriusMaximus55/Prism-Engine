package com.furiusmax.prismengine.client;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * Afterimages left by one layer
 */
final class Ghosts {
    private static final int MAX = 16;

    /** One frozen copy of a model, {@code data} being relative to {@code origin} */
    record Image(Vec3 origin, float[] data, byte[] texture, List<String> textures, int count, float born) {}

    final ArrayDeque<Image> list = new ArrayDeque<>();
    float last = -100;

    void add(Vec3 origin, BodyCapture.Mesh mesh, float now) {
        if (list.size() >= MAX) list.pollFirst();
        list.add(new Image(origin, Arrays.copyOf(mesh.data, mesh.count * BodyCapture.STRIDE),
                Arrays.copyOf(mesh.texture, mesh.count), List.copyOf(mesh.textures), mesh.count, now));
        last = now;
    }

    void expire(float oldest) {
        while (!list.isEmpty() && list.peekFirst().born() < oldest) list.pollFirst();
    }
}
