package com.furiusmax.prismengine.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * Measures the CPU and GPU time of each render stage over a fixed amount of frames
 * <p>
 * GPU time uses timestamp queries, which unlike elapsed time queries can coexist with the one of the F3 screen
 */
public final class PrismProfiler {
    public static final int FRAMES = 200;

    public enum Stage { BUILD, COLOR, SETUP, GLOW_DRAW, BLUR, COMPOSITE }

    private record Query(Stage stage, int begin, int end) {}

    private static final List<Query> QUERIES = new ArrayList<>();
    private static final long[] CPU = new long[Stage.values().length];
    private static Consumer<String> output;
    private static int remaining;
    private static Stage current;
    private static int beginQuery;
    private static long beginNanos;

    /**
     * Starts a measurement
     *
     * @param report receives one line per stage once the measurement is done
     */
    static void start(Consumer<String> report) {
        if (output != null) return;
        output = report;
        remaining = FRAMES;
    }

    /** Called once at the start of every frame */
    public static void frame() {
        if (output != null && remaining-- <= 0) report();
    }

    static void push(Stage stage) {
        if (output == null) return;
        current = stage;
        beginQuery = timestamp();
        beginNanos = System.nanoTime();
    }

    static void pop() {
        if (output == null || current == null) return;
        CPU[current.ordinal()] += System.nanoTime() - beginNanos;
        QUERIES.add(new Query(current, beginQuery, timestamp()));
        current = null;
    }

    private static int timestamp() {
        int id = GL15.glGenQueries();
        GL33.glQueryCounter(id, GL33.GL_TIMESTAMP);
        return id;
    }

    private static void report() {
        long[] gpu = new long[Stage.values().length];
        for (Query query : QUERIES) {
            // Blocks until the result is ready, acceptable for a one off diagnostic
            gpu[query.stage.ordinal()] += GL33.glGetQueryObjecti64(query.end, GL15.GL_QUERY_RESULT)
                    - GL33.glGetQueryObjecti64(query.begin, GL15.GL_QUERY_RESULT);
            GL15.glDeleteQueries(query.begin);
            GL15.glDeleteQueries(query.end);
        }
        output.accept("Average ms per frame (GPU / CPU):");
        for (Stage stage : Stage.values()) {
            int i = stage.ordinal();
            output.accept(String.format(Locale.ROOT, "%s: %.3f / %.3f", stage.name().toLowerCase(Locale.ROOT),
                    gpu[i] / 1e6 / FRAMES, CPU[i] / 1e6 / FRAMES));
        }
        QUERIES.clear();
        java.util.Arrays.fill(CPU, 0);
        output = null;
    }
}
