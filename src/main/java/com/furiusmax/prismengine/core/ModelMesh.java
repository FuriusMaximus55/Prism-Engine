package com.furiusmax.prismengine.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Triangles of a model used by particles, centered and scaled so its longest side measures one block
 *
 * @param data {@value #STRIDE} floats per vertex: position, texture coordinates and normal
 */
public record ModelMesh(float[] data) {
    public static final int STRIDE = 8;
    public static final int MAX_TRIANGLES = 20_000;
    /** Models that exist without any file */
    public static final List<String> BUILT_IN = List.of("sword", "rune", "plane", "rock", "crystal", "cube");

    public int vertices() {
        return data.length / STRIDE;
    }

    /**
     * @param name one of {@link #BUILT_IN}
     * @return the model, {@code null} if there is none with that name
     */
    public static ModelMesh builtIn(String name) {
        Builder b = new Builder();
        switch (name) {
            case "sword" -> {
                // Blade pointing up: two edges, two flat sides and a point
                b.blade(0.09f, 0.022f, -0.22f, 0.36f, 0.5f);
                b.box(-0.19f, -0.26f, -0.035f, 0.19f, -0.22f, 0.035f);
                b.box(-0.028f, -0.44f, -0.022f, 0.028f, -0.26f, 0.022f);
                b.box(-0.048f, -0.5f, -0.038f, 0.048f, -0.44f, 0.038f);
            }
            // Flat on the ground, for magic circles
            case "rune" -> b.quad(p(-0.5f, 0, 0.5f), p(0.5f, 0, 0.5f), p(0.5f, 0, -0.5f), p(-0.5f, 0, -0.5f));
            case "plane" -> b.quad(p(-0.5f, -0.5f, 0), p(0.5f, -0.5f, 0), p(0.5f, 0.5f, 0), p(-0.5f, 0.5f, 0));
            case "rock" -> b.rock();
            case "crystal" -> b.crystal(0.18f, 0.5f);
            case "cube" -> b.box(-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f);
            default -> {
                return null;
            }
        }
        return b.build(false);
    }

    /**
     * Reads a Wavefront OBJ file, the format exported by Blockbench and Blender. Materials are ignored,
     * the layer decides the texture
     *
     * @param text contents of the file
     * @return the model, centered and normalized
     * @throws IllegalArgumentException if it has no faces, too many triangles or a broken line
     */
    public static ModelMesh obj(String text) {
        List<float[]> positions = new ArrayList<>(), coordinates = new ArrayList<>(), normals = new ArrayList<>();
        Builder b = new Builder();
        int number = 0;
        for (String line : text.split("\n")) {
            number++;
            String[] parts = line.trim().split("\\s+");
            try {
                switch (parts[0]) {
                    case "v" -> positions.add(p(f(parts[1]), f(parts[2]), f(parts[3])));
                    case "vt" -> coordinates.add(new float[] {f(parts[1]), 1 - (parts.length > 2 ? f(parts[2]) : 0)});
                    case "vn" -> normals.add(p(f(parts[1]), f(parts[2]), f(parts[3])));
                    case "f" -> {
                        float[][] corners = new float[parts.length - 1][];
                        float[] flat = null;
                        for (int i = 1; i < parts.length; i++) {
                            String[] index = parts[i].split("/", -1);
                            float[] position = at(positions, index[0]);
                            float[] uv = index.length > 1 && !index[1].isEmpty() ? at(coordinates, index[1]) : new float[2];
                            float[] normal = index.length > 2 && !index[2].isEmpty() ? at(normals, index[2]) : null;
                            corners[i - 1] = new float[] {position[0], position[1], position[2], uv[0], uv[1],
                                    normal == null ? 0 : normal[0], normal == null ? 0 : normal[1],
                                    normal == null ? 0 : normal[2]};
                            if (normal == null) flat = p(0, 0, 0);
                        }
                        // Polygons become a fan of triangles
                        for (int i = 2; i < corners.length; i++) {
                            float[][] triangle = {corners[0].clone(), corners[i - 1].clone(), corners[i].clone()};
                            if (flat != null) {
                                float[] n = normal(triangle[0], triangle[1], triangle[2]);
                                for (float[] corner : triangle) System.arraycopy(n, 0, corner, 5, 3);
                            }
                            for (float[] corner : triangle) b.vertex(corner);
                            if (b.size() > MAX_TRIANGLES * 3) {
                                throw new IllegalArgumentException("more than " + MAX_TRIANGLES + " triangles");
                            }
                        }
                    }
                    default -> {}
                }
            } catch (IndexOutOfBoundsException | NumberFormatException e) {
                throw new IllegalArgumentException("broken line " + number + " in the model");
            }
        }
        if (b.size() == 0) throw new IllegalArgumentException("the model has no faces");
        return b.build(true);
    }

    private static float f(String text) {
        float value = Float.parseFloat(text);
        if (!Float.isFinite(value)) throw new NumberFormatException(text);
        return value;
    }

    /** OBJ indices start at one, negative ones count from the end */
    private static float[] at(List<float[]> list, String index) {
        int i = Integer.parseInt(index);
        return list.get(i < 0 ? list.size() + i : i - 1);
    }

    private static float[] p(float x, float y, float z) {
        return new float[] {x, y, z};
    }

    private static float[] normal(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-9f ? p(0, 1, 0) : p(x / length, y / length, z / length);
    }

    private static final class Builder {
        private final List<float[]> vertices = new ArrayList<>();

        int size() {
            return vertices.size();
        }

        void vertex(float[] v) {
            vertices.add(v);
        }

        void triangle(float[] a, float[] b, float[] c, float[] uva, float[] uvb, float[] uvc) {
            float[] n = normal(a, b, c);
            vertex(new float[] {a[0], a[1], a[2], uva[0], uva[1], n[0], n[1], n[2]});
            vertex(new float[] {b[0], b[1], b[2], uvb[0], uvb[1], n[0], n[1], n[2]});
            vertex(new float[] {c[0], c[1], c[2], uvc[0], uvc[1], n[0], n[1], n[2]});
        }

        /** Corners counter clockwise starting at the bottom left one */
        void quad(float[] a, float[] b, float[] c, float[] d) {
            float[] u0 = {0, 1}, u1 = {1, 1}, u2 = {1, 0}, u3 = {0, 0};
            triangle(a, b, c, u0, u1, u2);
            triangle(a, c, d, u0, u2, u3);
        }

        void box(float x0, float y0, float z0, float x1, float y1, float z1) {
            quad(p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1));
            quad(p(x1, y0, z0), p(x0, y0, z0), p(x0, y1, z0), p(x1, y1, z0));
            quad(p(x1, y0, z1), p(x1, y0, z0), p(x1, y1, z0), p(x1, y1, z1));
            quad(p(x0, y0, z0), p(x0, y0, z1), p(x0, y1, z1), p(x0, y1, z0));
            quad(p(x0, y1, z1), p(x1, y1, z1), p(x1, y1, z0), p(x0, y1, z0));
            quad(p(x0, y0, z0), p(x1, y0, z0), p(x1, y0, z1), p(x0, y0, z1));
        }

        void blade(float width, float depth, float bottom, float shoulder, float tip) {
            float[][] low = {p(-width, bottom, 0), p(0, bottom, depth), p(width, bottom, 0), p(0, bottom, -depth)};
            float[][] high = {p(-width, shoulder, 0), p(0, shoulder, depth), p(width, shoulder, 0), p(0, shoulder, -depth)};
            float[] point = p(0, tip, 0);
            for (int i = 0; i < 4; i++) {
                int next = (i + 1) % 4;
                quad(low[i], low[next], high[next], high[i]);
                triangle(high[i], high[next], point, new float[] {0, 0}, new float[] {1, 0}, new float[] {0.5f, 0});
            }
        }

        void crystal(float radius, float half) {
            float[][] ring = new float[6][];
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3;
                ring[i] = p((float) Math.cos(a) * radius, 0, (float) -Math.sin(a) * radius);
            }
            float[] top = p(0, half, 0), bottom = p(0, -half, 0);
            float[] u0 = {0, 0.5f}, u1 = {1, 0.5f}, up = {0.5f, 0}, down = {0.5f, 1};
            for (int i = 0; i < 6; i++) {
                float[] a = ring[i], b = ring[(i + 1) % 6];
                triangle(a, b, top, u0, u1, up);
                triangle(b, a, bottom, u1, u0, down);
            }
        }

        /** An icosahedron with its corners pushed in and out, always the same one */
        void rock() {
            float t = (1 + (float) Math.sqrt(5)) / 2;
            float[][] corners = {
                    {-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t},
                    {0, -1, -t}, {0, 1, -t}, {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
            Random random = new Random(7);
            for (float[] corner : corners) {
                float k = 0.65f + random.nextFloat() * 0.35f;
                for (int i = 0; i < 3; i++) corner[i] *= k;
            }
            int[] faces = {0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6,
                    7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1};
            for (int i = 0; i < faces.length; i += 3) {
                triangle(corners[faces[i]], corners[faces[i + 1]], corners[faces[i + 2]],
                        new float[] {0, 1}, new float[] {1, 1}, new float[] {0.5f, 0});
            }
            normalize();
        }

        /** Centers the vertices and scales them so the longest side measures one */
        private void normalize() {
            float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
            float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (float[] v : vertices) {
                for (int i = 0; i < 3; i++) {
                    min[i] = Math.min(min[i], v[i]);
                    max[i] = Math.max(max[i], v[i]);
                }
            }
            float longest = Math.max(1e-6f, Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2])));
            for (float[] v : vertices) {
                for (int i = 0; i < 3; i++) v[i] = (v[i] - (min[i] + max[i]) / 2) / longest;
            }
        }

        ModelMesh build(boolean normalize) {
            if (normalize) normalize();
            float[] out = new float[vertices.size() * STRIDE];
            for (int i = 0; i < vertices.size(); i++) System.arraycopy(vertices.get(i), 0, out, i * STRIDE, STRIDE);
            return new ModelMesh(out);
        }
    }
}
