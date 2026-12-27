package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismEngine;
import com.furiusmax.prismengine.client.shader.ShaderPrograms;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.furiusmax.prismengine.core.ModelMesh;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

/**
 * Draws sprites and meshes with GPU instancing
 * <p>
 * The shape is uploaded once and each instance only streams a handful of bytes. Vanilla shader instances
 * do not support per instance attributes, so the programs are managed here
 */
final class PrismInstancer {
    static final int SPRITE_STRIDE = 24, MESH_STRIDE = 40, MODEL_STRIDE = 40;
    private static final int AROUND = 32, SPHERE_ROWS = 12;

    enum Kind { SPRITE, RING, SPHERE, CYLINDER, MODEL }

    private record Shape(int buffer, int vertices) {}

    /** Uploaded models, keyed by identity so a reloaded file gets a new buffer */
    private static final Map<ModelMesh, Shape> MODELS = new IdentityHashMap<>();

    /** GPU objects of one batch, reused across frames */
    static final class Buffer {
        private final int vao = GL30.glGenVertexArrays();
        private final int vbo = GL15.glGenBuffers();
        private Kind kind;
        private int instances;
        private Shape model;
        private int columns = 1, rows = 1;
        private boolean solid;
    }

    private static int spriteProgram, meshProgram, modelProgram;
    private static int quad, flat, sphere, fineQuad;
    private static final int FINE = 12;

    /** Drops the programs so they get rebuilt from the current resources */
    static void reset() {
        if (spriteProgram != 0) GL20.glDeleteProgram(spriteProgram);
        if (meshProgram != 0) GL20.glDeleteProgram(meshProgram);
        if (modelProgram != 0) GL20.glDeleteProgram(modelProgram);
        spriteProgram = meshProgram = modelProgram = 0;
        MODELS.values().forEach(shape -> GL15.glDeleteBuffers(shape.buffer()));
        MODELS.clear();
    }

    /**
     * @param model shape of the particles, only used by {@link Kind#MODEL}
     * @param columns frames per row of the sprite sheet
     * @param rows rows of the sprite sheet
     * @param solid whether the particles cover what is behind
     */
    static void upload(Buffer target, Kind kind, InstanceData data, ModelMesh model, int columns, int rows,
                       boolean solid) {
        init();
        target.columns = columns;
        target.rows = rows;
        target.solid = solid;
        target.model = model == null ? null : model(model);
        target.kind = kind;
        target.instances = data.count();

        GlStateManager._glBindVertexArray(target.vao);
        // The batch may have been used by another kind with more attributes
        for (int i = 0; i < 7; i++) GL20.glDisableVertexAttribArray(i);
        if (kind == Kind.MODEL) {
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, target.model.buffer());
            int stride = ModelMesh.STRIDE * 4;
            attribute(0, 3, GL11.GL_FLOAT, false, stride, 0, 0);
            attribute(1, 2, GL11.GL_FLOAT, false, stride, 12, 0);
            attribute(2, 3, GL11.GL_FLOAT, false, stride, 20, 0);
        } else {
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, shape(kind));
            attribute(0, 2, GL11.GL_FLOAT, false, 8, 0, 0);
        }

        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, target.vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data.view(), GL15.GL_STREAM_DRAW);
        if (kind == Kind.MODEL) {
            attribute(3, 4, GL11.GL_FLOAT, false, MODEL_STRIDE, 0, 1);
            attribute(4, 4, GL11.GL_FLOAT, false, MODEL_STRIDE, 16, 1);
            attribute(5, 4, GL11.GL_UNSIGNED_BYTE, true, MODEL_STRIDE, 32, 1);
            attribute(6, 4, GL11.GL_UNSIGNED_BYTE, true, MODEL_STRIDE, 36, 1);
        } else if (kind == Kind.SPRITE) {
            attribute(1, 4, GL11.GL_FLOAT, false, SPRITE_STRIDE, 0, 1);
            attribute(2, 4, GL11.GL_UNSIGNED_BYTE, true, SPRITE_STRIDE, 16, 1);
            attribute(3, 4, GL11.GL_UNSIGNED_BYTE, true, SPRITE_STRIDE, 20, 1);
        } else {
            attribute(1, 4, GL11.GL_FLOAT, false, MESH_STRIDE, 0, 1);
            attribute(2, 4, GL11.GL_FLOAT, false, MESH_STRIDE, 16, 1);
            attribute(3, 4, GL11.GL_UNSIGNED_BYTE, true, MESH_STRIDE, 32, 1);
            attribute(4, 1, GL11.GL_FLOAT, false, MESH_STRIDE, 36, 1);
        }
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        VertexBuffer.unbind();
    }

    /**
     * Draws a batch with the current blend and depth state
     *
     * @param texture GL id of the material
     * @param alpha multiplier applied to the color of every instance
     * @param sceneDepth depth texture for the manual depth test of the bloom pass, {@code 0} to skip it
     * @param targetWidth width of the bound framebuffer, only used with {@code sceneDepth}
     * @param targetHeight height of the bound framebuffer, only used with {@code sceneDepth}
     * @param material shader graph replacing the textured program, may be {@code null}
     * @param soft fade distance of soft particles, {@code 0} for none
     */
    static void draw(Buffer batch, int texture, float alpha, Vector3f right, Vector3f up,
                     int sceneDepth, float targetWidth, float targetHeight, ShaderPrograms.Ready material, float soft) {
        int program = material != null ? material.id() : batch.kind == Kind.SPRITE ? spriteProgram
                : batch.kind == Kind.MODEL ? modelProgram : meshProgram;
        GlStateManager._glUseProgram(program);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer matrix = stack.mallocFloat(16);
            GL20.glUniformMatrix4fv(location(program, "ModelViewMat"), false,
                    RenderSystem.getModelViewMatrix().get(matrix));
            GL20.glUniformMatrix4fv(location(program, "ProjMat"), false,
                    RenderSystem.getProjectionMatrix().get(matrix));
        }
        if (batch.kind == Kind.SPRITE) {
            GL20.glUniform3f(location(program, "CameraRight"), right.x, right.y, right.z);
            GL20.glUniform3f(location(program, "CameraUp"), up.x, up.y, up.z);
        } else if (batch.kind != Kind.MODEL) {
            GL20.glUniform1i(location(program, "Shape"), batch.kind.ordinal() - 1);
        }
        GL20.glUniform2f(location(program, "Frames"), batch.columns, batch.rows);
        GL20.glUniform1f(location(program, "Solid"), batch.solid ? 1 : 0);
        GL20.glUniform4f(location(program, "ColorModulator"), 1, 1, 1, alpha);
        // With soft particles the hardware does the depth test, the copy is only used to fade them
        GL20.glUniform1f(location(program, "DepthTest"), sceneDepth != 0 && soft == 0 ? 1 : 0);
        GL20.glUniform1f(location(program, "Soft"), soft);
        GL20.glUniform2f(location(program, "TargetSize"), targetWidth, targetHeight);
        GL20.glUniform1i(location(program, "Sampler0"), 0);
        GL20.glUniform1i(location(program, "SceneDepth"), 1);

        if (material != null) ShaderPrograms.bind(material);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(sceneDepth);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);

        GlStateManager._glBindVertexArray(batch.vao);
        int count = batch.kind == Kind.MODEL ? batch.model.vertices() : vertices(batch.kind);
        if (batch.kind == Kind.SPRITE) {
            // A material that moves vertices needs more of them than the four corners
            boolean fine = material != null && material.graph().vertex() != null;
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, fine ? fineQuad : quad);
            attribute(0, 2, GL11.GL_FLOAT, false, 8, 0, 0);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            if (fine) count = FINE * FINE * 6;
        }
        GL31.glDrawArraysInstanced(GL11.GL_TRIANGLES, 0, count, batch.instances);
        GlStateManager._glBindVertexArray(0);

        ShaderPrograms.finish();
        VertexBuffer.unbind(); // Invalidates the buffer cached by vanilla
    }

    private static int location(int program, String name) {
        return GL20.glGetUniformLocation(program, name);
    }

    private static void attribute(int index, int size, int type, boolean normalized, int stride, int offset,
                                  int divisor) {
        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, size, type, normalized, stride, offset);
        GL33.glVertexAttribDivisor(index, divisor);
    }

    private static int shape(Kind kind) {
        return switch (kind) {
            case SPRITE -> quad;
            case SPHERE -> sphere;
            case RING, CYLINDER -> flat;
            case MODEL -> throw new IllegalStateException("Models have their own buffers");
        };
    }

    private static int vertices(Kind kind) {
        return switch (kind) {
            case SPRITE -> 6;
            case SPHERE -> AROUND * SPHERE_ROWS * 6;
            case RING, CYLINDER -> AROUND * 6;
            case MODEL -> 0;
        };
    }

    private static Shape model(ModelMesh mesh) {
        return MODELS.computeIfAbsent(mesh, m -> new Shape(staticBuffer(m.data()), m.vertices()));
    }

    private static void init() {
        if (quad == 0) {
            quad = staticBuffer(new float[] {-1, -1, 1, -1, 1, 1, -1, -1, 1, 1, -1, 1});
            flat = staticBuffer(grid(AROUND, 1));
            sphere = staticBuffer(grid(AROUND, SPHERE_ROWS));
            float[] dense = grid(FINE, FINE);
            for (int i = 0; i < dense.length; i++) dense[i] = dense[i] * 2 - 1;
            fineQuad = staticBuffer(dense);
        }
        if (spriteProgram == 0) {
            spriteProgram = program("sprite", "Corner", "CenterSize", "Color", "Particle");
            meshProgram = program("mesh", "Corner", "CenterRadius", "Params", "Color", "Tile");
            modelProgram = program("model", "Position", "UV", "Normal", "CenterSize", "Rotation", "Color", "Particle");
        }
    }

    private static float[] grid(int columns, int rows) {
        float[] out = new float[columns * rows * 12];
        int n = 0;
        for (int c = 0; c < columns; c++) {
            for (int r = 0; r < rows; r++) {
                float u0 = c / (float) columns, u1 = (c + 1) / (float) columns;
                float v0 = r / (float) rows, v1 = (r + 1) / (float) rows;
                for (float value : new float[] {u0, v0, u1, v0, u1, v1, u0, v0, u1, v1, u0, v1}) out[n++] = value;
            }
        }
        return out;
    }

    private static int staticBuffer(float[] data) {
        int id = GL15.glGenBuffers();
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        return id;
    }

    private static int program(String vertex, String... attributes) {
        int program = GL20.glCreateProgram();
        int vs = compile(GL20.GL_VERTEX_SHADER, "shaders/instanced/" + vertex + ".vsh");
        int fs = compile(GL20.GL_FRAGMENT_SHADER, "shaders/core/prism_glow.fsh");
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        for (int i = 0; i < attributes.length; i++) GL20.glBindAttribLocation(program, i, attributes[i]);
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Cannot link " + vertex + ": " + GL20.glGetProgramInfoLog(program));
        }
        return program;
    }

    private static int compile(int type, String path) {
        var location = ResourceLocation.fromNamespaceAndPath(PrismEngine.ID, path);
        int shader = GL20.glCreateShader(type);
        try (var in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(location).open()) {
            GL20.glShaderSource(shader, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + location, e);
        }
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Cannot compile " + location + ": " + GL20.glGetShaderInfoLog(shader));
        }
        return shader;
    }
}
