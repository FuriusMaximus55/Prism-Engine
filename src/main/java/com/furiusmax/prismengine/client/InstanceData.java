package com.furiusmax.prismengine.client;

import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;

/** Growable off heap buffer holding the per instance attributes of one batch */
final class InstanceData {
    private ByteBuffer buffer = MemoryUtil.memAlloc(4096);
    private int count;

    void clear() {
        buffer.clear();
        count = 0;
    }

    /** Reserves room for one instance of {@code stride} bytes */
    void next(int stride) {
        if (buffer.remaining() < stride) buffer = MemoryUtil.memRealloc(buffer, buffer.capacity() * 2);
        count++;
    }

    void put(float a, float b, float c, float d) {
        buffer.putFloat(a).putFloat(b).putFloat(c).putFloat(d);
    }

    void put(float value) {
        buffer.putFloat(value);
    }

    void color(int argb) {
        buffer.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
    }

    /** Age, random number and sheet frame of a particle, as normalized bytes followed by padding */
    void particle(float age, float seed, int frame) {
        buffer.put((byte) (int) (age * 255)).put((byte) (int) (seed * 255)).put((byte) frame).put((byte) 0);
    }

    int count() {
        return count;
    }

    /** @return a view over the written bytes, ready to be uploaded */
    ByteBuffer view() {
        return buffer.duplicate().flip();
    }
}
