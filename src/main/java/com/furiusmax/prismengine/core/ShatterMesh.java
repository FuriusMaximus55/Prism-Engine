package com.furiusmax.prismengine.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Cuts the faces of a model into small irregular triangles, keeping their texture coordinates */
public final class ShatterMesh {
    private static final int WANTED = 700, MAX = 2400;

    private ShatterMesh() {
    }

    /**
     * @param corners x, y, z, u and v of three corners, one after another
     * @param texture index of the texture of the face it comes from
     * @param center middle of the triangle
     */
    public record Piece(float[] corners, int texture, float[] center) {}

    /**
     * @param quads corners of four cornered faces, five numbers each
     * @param textures texture index of every face
     * @return the pieces
     */
    public static List<Piece> cut(float[] quads, int[] textures) {
        int faces = textures.length;
        float total = 0;
        for (int f = 0; f < faces; f++) total += length(quads, f, 0, 1) * length(quads, f, 0, 3);
        float cell = Math.max(0.1f, (float) Math.sqrt(total * 2 / WANTED));
        Random random = new Random(5);
        List<Piece> pieces = new ArrayList<>();
        for (int f = 0; f < faces && pieces.size() < MAX; f++) {
            int across = Math.max(1, Math.min(8, Math.round(length(quads, f, 0, 1) / cell)));
            int down = Math.max(1, Math.min(8, Math.round(length(quads, f, 0, 3) / cell)));
            float[][][] grid = new float[across + 1][down + 1][];
            for (int i = 0; i <= across; i++) {
                for (int k = 0; k <= down; k++) {
                    float u = i / (float) across, v = k / (float) down;
                    // Inner points are shaken, the rim stays so the outline holds
                    if (i > 0 && i < across) u += (random.nextFloat() - 0.5f) * 0.7f / across;
                    if (k > 0 && k < down) v += (random.nextFloat() - 0.5f) * 0.7f / down;
                    float[] point = new float[5];
                    for (int n = 0; n < 5; n++) {
                        float top = at(quads, f, 0, n) + (at(quads, f, 1, n) - at(quads, f, 0, n)) * u;
                        float bottom = at(quads, f, 3, n) + (at(quads, f, 2, n) - at(quads, f, 3, n)) * u;
                        point[n] = top + (bottom - top) * v;
                    }
                    grid[i][k] = point;
                }
            }
            for (int i = 0; i < across; i++) {
                for (int k = 0; k < down; k++) {
                    float[] a = grid[i][k], b = grid[i + 1][k], c = grid[i + 1][k + 1], d = grid[i][k + 1];
                    if (random.nextBoolean()) {
                        pieces.add(piece(a, b, c, textures[f]));
                        pieces.add(piece(a, c, d, textures[f]));
                    } else {
                        pieces.add(piece(a, b, d, textures[f]));
                        pieces.add(piece(b, c, d, textures[f]));
                    }
                }
            }
        }
        return pieces;
    }

    private static Piece piece(float[] a, float[] b, float[] c, int texture) {
        float[] corners = new float[15], center = new float[3];
        System.arraycopy(a, 0, corners, 0, 5);
        System.arraycopy(b, 0, corners, 5, 5);
        System.arraycopy(c, 0, corners, 10, 5);
        for (int n = 0; n < 3; n++) center[n] = (a[n] + b[n] + c[n]) / 3;
        return new Piece(corners, texture, center);
    }

    private static float at(float[] quads, int face, int corner, int n) {
        return quads[(face * 4 + corner) * 5 + n];
    }

    private static float length(float[] quads, int face, int from, int to) {
        float x = at(quads, face, to, 0) - at(quads, face, from, 0), y = at(quads, face, to, 1) - at(quads, face, from, 1),
                z = at(quads, face, to, 2) - at(quads, face, from, 2);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
