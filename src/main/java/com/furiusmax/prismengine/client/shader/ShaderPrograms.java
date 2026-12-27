package com.furiusmax.prismengine.client.shader;

import com.furiusmax.prismengine.PrismEngine;
import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.shader.GlslCompiler;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import com.furiusmax.prismengine.core.shader.ShaderParams;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * GL programs built from shader graphs, compiled on first use and cached by their source
 */
public final class ShaderPrograms {
    /** Vertex shader paired with the generated fragment shader */
    public enum Stage {
        SPRITE("instanced/sprite", "Corner", "CenterSize", "Color", "Particle"),
        MESH("instanced/mesh", "Corner", "CenterRadius", "Params", "Color", "Tile"),
        MODEL("instanced/model", "Position", "UV", "Normal", "CenterSize", "Rotation", "Color", "Particle"),
        QUADS("graph/quads", "Position", "UV0", "Color"),
        SCREEN("graph/screen", "Corner");

        private final String vertex;
        private final String[] attributes;

        Stage(String vertex, String... attributes) {
            this.vertex = vertex;
            this.attributes = attributes;
        }
    }

    /**
     * A program ready to be drawn with
     *
     * @param id GL program
     * @param graph values and textures that go with it
     */
    public record Ready(int id, GlslCompiler.Program graph) {}

    /** A record so looking a program up every frame reuses the cached hash of the source */
    private record Key(Stage stage, String source, String vertex) {}

    private static int history;

    private static final int CACHE_SIZE = 256;
    private static final long START = System.currentTimeMillis();

    /** Compiled graphs by id, rebuilt when the file content changes */
    private static final Map<ResourceLocation, Map.Entry<String, GlslCompiler.Program>> GRAPHS = new HashMap<>();
    private static final Map<ResourceLocation, String> OVERRIDES = new HashMap<>();
    /** Linked programs, the least recently used get deleted */
    private static final Map<Key, Integer> PROGRAMS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Integer> eldest) {
            if (size() <= CACHE_SIZE) return false;
            if (eldest.getValue() != 0) GL20.glDeleteProgram(eldest.getValue());
            return true;
        }
    };
    /** Driver messages of the shaders that failed, shown by the editor */
    private static final Map<Key, String> ERRORS = new HashMap<>();
    private static int triangle, triangleArray;

    private ShaderPrograms() {}

    /** Shows unsaved content under an id, {@code null} removes it */
    public static void override(ResourceLocation id, String json) {
        if (json == null) OVERRIDES.remove(id);
        else OVERRIDES.put(id, json);
    }

    /** @return the program of a shader file, {@code null} if it is missing or broken */
    public static Ready get(ResourceLocation id, Stage stage) {
        String text = OVERRIDES.containsKey(id) ? OVERRIDES.get(id) : PrismLibrary.INSTANCE.shaderSource(id);
        if (text == null) return null;
        var cached = GRAPHS.get(id);
        if (cached == null || !cached.getKey().equals(text)) {
            GlslCompiler.Program compiled = null;
            try {
                compiled = GlslCompiler.compile(ShaderGraph.parse(text), null);
            } catch (IllegalArgumentException e) {
                LogUtils.getLogger().error("Error in shader {}: {}", id, e.getMessage());
            }
            cached = new AbstractMap.SimpleEntry<>(text, compiled);
            GRAPHS.put(id, cached);
        }
        return cached.getValue() == null ? null : link(cached.getValue(), stage);
    }

    /** @return the program of an already generated fragment shader, {@code null} if the driver rejects it */
    public static Ready link(GlslCompiler.Program graph, Stage stage) {
        Key key = new Key(stage, graph.source(), graph.vertex());
        Integer program = PROGRAMS.get(key);
        if (program == null) {
            try {
                program = build(stage, graph.source(), graph.vertex());
            } catch (IllegalStateException e) {
                // Remembered as broken so it is not retried every frame
                LogUtils.getLogger().error("{}", e.getMessage());
                ERRORS.put(key, e.getMessage());
                program = 0;
            }
            PROGRAMS.put(key, program);
        }
        return program == 0 ? null : new Ready(program, graph);
    }

    /** @return why the driver rejected a shader, {@code null} if it did not */
    public static String error(GlslCompiler.Program graph, Stage stage) {
        return ERRORS.get(new Key(stage, graph.source(), graph.vertex()));
    }

    /** Uploads the values, time and textures of the graph to the program in use */
    public static void bind(Ready ready) {
        int program = ready.id();
        GL20.glUniform4fv(location(program, "V"), ShaderParams.apply(ready.graph()));
        GL20.glUniform1f(location(program, "Time"), (System.currentTimeMillis() - START) % 3_600_000 / 1000f);
        GL20.glUniform1i(location(program, "Scene"), 0);
        GL20.glUniform1i(location(program, "SceneDepth"), 1);
        GL20.glUniform1i(location(program, "WorldDepth"), 6);
        GL20.glUniform1i(location(program, "History"), 7);
        int world = location(program, "InvViewProj");
        if (world >= 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                GL20.glUniformMatrix4fv(world, false, WorldCapture.inverse().get(stack.mallocFloat(16)));
            }
            float[] camera = WorldCapture.camera();
            GL20.glUniform3f(location(program, "CameraPos"), camera[0], camera[1], camera[2]);
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE6);
        GlStateManager._bindTexture(WorldCapture.texture());
        GlStateManager._activeTexture(GL13.GL_TEXTURE7);
        GlStateManager._bindTexture(history);
        List<String> textures = ready.graph().textures();
        for (int i = 0; i < textures.size(); i++) {
            ResourceLocation file = UserTextures.resolve(textures.get(i));
            int texture = Minecraft.getInstance().getTextureManager().getTexture(file).getId();
            GL20.glUniform1i(location(program, "Tex" + i), 2 + i);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2 + i);
            GlStateManager._bindTexture(texture);
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    /**
     * Sets everything needed to draw geometry with a material using the current matrices
     *
     * @param alpha multiplier applied to the whole output
     * @param sceneDepth depth texture for the manual depth test of the glow pass, {@code 0} to skip it
     */
    public static void use(Ready ready, float alpha, int sceneDepth, float targetWidth, float targetHeight) {
        use(ready, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), alpha, sceneDepth,
                targetWidth, targetHeight);
    }

    /** Discards pixels less opaque than this in the program in use, zero keeps them all */
    public static void cutoff(Ready ready, float alpha) {
        GL20.glUniform1f(location(ready.id(), "Cutoff"), alpha);
    }

    /** Same, with the matrices that were current when the geometry was recorded */
    public static void use(Ready ready, Matrix4f modelView, Matrix4f projection, float alpha, int sceneDepth,
                           float targetWidth, float targetHeight) {
        GlStateManager._glUseProgram(ready.id());
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer matrix = stack.mallocFloat(16);
            GL20.glUniformMatrix4fv(location(ready.id(), "ModelViewMat"), false,
                    modelView.get(matrix));
            GL20.glUniformMatrix4fv(location(ready.id(), "ProjMat"), false, projection.get(matrix));
        }
        GL20.glUniform4f(location(ready.id(), "ColorModulator"), 1, 1, 1, alpha);
        GL20.glUniform1f(location(ready.id(), "DepthTest"), sceneDepth != 0 ? 1 : 0);
        GL20.glUniform2f(location(ready.id(), "TargetSize"), targetWidth, targetHeight);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(sceneDepth);
        bind(ready);
    }

    /**
     * Covers the bound framebuffer with a {@link Stage#SCREEN} program
     *
     * @param scene texture read by the view nodes
     * @param tint RGB standing in for the layer color of material previews
     */
    public static void fullscreen(Ready ready, int scene, int tint) {
        fullscreen(ready, scene, tint, scene);
    }

    /** @param previous what the effect drew last frame, read by the feedback blocks */
    public static void fullscreen(Ready ready, int scene, int tint, int previous) {
        if (triangle == 0) {
            triangle = GL15.glGenBuffers();
            triangleArray = GL30.glGenVertexArrays();
            GlStateManager._glBindVertexArray(triangleArray);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, triangle);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {-1, -1, 3, -1, -1, 3}, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 8, 0);
            GlStateManager._glBindVertexArray(0);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        }
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        GlStateManager._glUseProgram(ready.id());
        GL20.glUniform4f(location(ready.id(), "ColorModulator"), 1, 1, 1, 1);
        GL20.glUniform4f(location(ready.id(), "Tint"), (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f,
                (tint & 255) / 255f, 1);
        GL20.glUniform1f(location(ready.id(), "DepthTest"), 0);
        history = previous;
        bind(ready);
        GlStateManager._bindTexture(scene);
        GlStateManager._glBindVertexArray(triangleArray);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._glBindVertexArray(0);
        finish();

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Releases the program and texture units */
    public static void finish() {
        history = 0;
        GlStateManager._activeTexture(GL13.GL_TEXTURE6);
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE7);
        GlStateManager._bindTexture(0);
        for (int i = 0; i < ShaderGraph.MAX_TEXTURES; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE2 + i);
            GlStateManager._bindTexture(0);
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._glUseProgram(0);
    }

    /** Drops every program so they get rebuilt from the current resources */
    public static void reset() {
        PROGRAMS.values().forEach(program -> {
            if (program != 0) GL20.glDeleteProgram(program);
        });
        PROGRAMS.clear();
        GRAPHS.clear();
        ERRORS.clear();
    }

    private static int location(int program, String name) {
        return GL20.glGetUniformLocation(program, name);
    }

    /** Fills the hooks of a vertex shader with the movement of a material */
    private static String displaced(String vertex, String movement) {
        if (movement == null) return vertex;
        return vertex.replace("//#prism_declare", movement).replace("//#prism_apply ", "");
    }

    private static int build(Stage stage, String fragment, String movement) {
        var location = ResourceLocation.fromNamespaceAndPath(PrismEngine.ID, "shaders/" + stage.vertex + ".vsh");
        String vertex;
        try (var in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(location).open()) {
            vertex = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + location, e);
        }
        int program = GL20.glCreateProgram();
        int vs = compile(GL20.GL_VERTEX_SHADER, displaced(vertex, movement));
        int fs = compile(GL20.GL_FRAGMENT_SHADER, fragment);
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        for (int i = 0; i < stage.attributes.length; i++) GL20.glBindAttribLocation(program, i, stage.attributes[i]);
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Cannot link shader graph: " + GL20.glGetProgramInfoLog(program));
        }
        return program;
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Cannot compile shader graph: " + GL20.glGetShaderInfoLog(shader));
        }
        return shader;
    }
}
