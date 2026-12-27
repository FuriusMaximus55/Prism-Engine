package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.furiusmax.prismengine.client.shader.UserTextures;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Keeps the shape of the entities and held items that effects care about, as the game draws them
 * <p>
 * Nothing is recorded unless a running effect asked for it a moment ago
 */
public final class BodyCapture {
    /** Position, normal and texture coordinates */
    static final int STRIDE = 8;
    private static final Pattern TEXTURE = Pattern.compile("texture\\[Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)]");
    private static final Map<RenderType, String> TEXTURES = new IdentityHashMap<>();
    private static final int MAX_VERTICES = 6000;
    /** Frames a request or a recording stays valid */
    private static final int FRESH = 3, WANTED = 40;

    /** Quads of a model, relative to the position of its entity */
    static final class Mesh {
        float[] data = new float[STRIDE * 512];
        int count;
        /** Which of {@link #textures} each vertex uses, its transparent pixels cut the silhouette */
        byte[] texture = new byte[512];
        final List<String> textures = new ArrayList<>();
        private long frame;
    }

    /** Transform of a held item, from item space to the world or, in first person, to the camera */
    private record Held(Matrix4f matrix, Vec3 origin, long frame) {}

    private static final Map<Integer, Long> BODIES = new HashMap<>(), ITEMS = new HashMap<>();
    private static final Map<Integer, Mesh> MESHES = new HashMap<>();
    private static final Map<Long, Held> HELD = new HashMap<>(), HELD_VIEW = new HashMap<>();
    /** Entity being drawn right now, items drawn meanwhile belong to it */
    private static Entity current;

    private BodyCapture() {}

    static void wantBody(Entity entity) {
        BODIES.put(entity.getId(), HandTracker.frame());
    }

    static void wantItem(Entity entity) {
        ITEMS.put(entity.getId(), HandTracker.frame());
    }

    static void clear() {
        BODIES.clear();
        ITEMS.clear();
        MESHES.clear();
        HELD.clear();
        HELD_VIEW.clear();
        current = null;
    }

    /** @return the last recording of the entity, {@code null} if it was not drawn lately */
    static Mesh mesh(Entity entity) {
        Mesh mesh = MESHES.get(entity.getId());
        return mesh != null && HandTracker.frame() - mesh.frame <= FRESH ? mesh : null;
    }

    /**
     * @param point item pixels, from 0 to 16 on both axes
     * @return where that point of the held item was drawn, {@code null} if the item was not drawn lately
     */
    static Vec3 item(Entity entity, HumanoidArm arm, float[] point, boolean view) {
        Held held = (view ? HELD_VIEW : HELD).get(key(entity, arm));
        if (held == null || HandTracker.frame() - held.frame > 1) return null;
        Vector3f p = held.matrix.transformPosition(new Vector3f(point[0] / 16, point[1] / 16, 0.5f));
        return held.origin.add(p.x, p.y, p.z);
    }

    private static long key(Entity entity, HumanoidArm arm) {
        return (long) entity.getId() * 2 + arm.ordinal();
    }

    private static boolean wanted(Map<Integer, Long> requests, Entity entity) {
        Long frame = requests.get(entity.getId());
        return frame != null && HandTracker.frame() - frame <= WANTED;
    }

    /**
     * Called before an entity is drawn
     *
     * @return the source to draw it into, recording if some effect asked for this entity
     */
    public static MultiBufferSource begin(MultiBufferSource buffers, Entity entity) {
        current = entity;
        if (BODIES.isEmpty() || !HandTracker.inLevel() || IrisCompat.shadowPass() || !wanted(BODIES, entity)) {
            return buffers;
        }
        return new Recorder(buffers);
    }

    /**
     * Called once the entity has been drawn
     *
     * @param source what {@link #begin} returned
     */
    public static void end(MultiBufferSource source, Entity entity, float partial) {
        current = null;
        if (!(source instanceof Recorder r) || r.mesh.count < 4) return;
        // Poses are relative to the camera, the recording is kept relative to the entity
        Vec3 offset = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(entity.getPosition(partial));
        float[] data = r.mesh.data;
        for (int i = 0; i < r.mesh.count; i++) {
            data[i * STRIDE] += (float) offset.x;
            data[i * STRIDE + 1] += (float) offset.y;
            data[i * STRIDE + 2] += (float) offset.z;
        }
        r.mesh.count -= r.mesh.count % 4;
        r.mesh.frame = HandTracker.frame();
        // Entities that are gone would otherwise keep their recording
        MESHES.values().removeIf(old -> r.mesh.frame - old.frame > WANTED);
        MESHES.put(entity.getId(), r.mesh);
    }

    /**
     * Draws an entity with its renderer into memory only, nothing reaches the screen
     *
     * @return its shape relative to its position
     */
    static Mesh record(Entity entity, float partial) {
        Recorder recorder = new Recorder(type -> NOWHERE);
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        renderer.render(entity, entity.getViewYRot(partial), partial, new PoseStack(), recorder, 0xF000F0);
        recorder.mesh.count -= recorder.mesh.count % 4;
        return recorder.mesh;
    }

    /** Swallows vertices */
    private static final VertexConsumer NOWHERE = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };

    /** Called for every item model drawn, only the ones in a hand matter */
    public static void heldItem(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
                                BakedModel model) {
        if (ITEMS.isEmpty() || stack.isEmpty()) return;
        boolean first = context.firstPerson();
        if (!first && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return;
        Entity entity = first ? Minecraft.getInstance().player : current;
        if (entity == null || !wanted(ITEMS, entity)) return;
        if (!first && (!HandTracker.inLevel() || IrisCompat.shadowPass())) return;

        pose.pushPose();
        model.applyTransform(context, pose, left);
        pose.translate(-0.5f, -0.5f, -0.5f);
        Matrix4f matrix = first ? new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose())
                : new Matrix4f(pose.last().pose());
        pose.popPose();
        Vec3 origin = first ? Vec3.ZERO : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        (first ? HELD_VIEW : HELD).put(key(entity, left ? HumanoidArm.LEFT : HumanoidArm.RIGHT),
                new Held(matrix, origin, HandTracker.frame()));
    }

    /** The texture of a render type, which the game only exposes through its description */
    private static String textureOf(RenderType type) {
        return TEXTURES.computeIfAbsent(type, t -> {
            Matcher found = TEXTURE.matcher(t.toString());
            return found.find() ? found.group(1) : UserTextures.resolve("prismengine:white").toString();
        });
    }

    /** Forwards everything to the game while keeping the shape */
    private static final class Recorder implements MultiBufferSource {
        private final MultiBufferSource delegate;
        private final Mesh mesh = new Mesh();

        private Recorder(MultiBufferSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            VertexConsumer target = delegate.getBuffer(type);
            boolean model = type.mode() == VertexFormat.Mode.QUADS && type.format() == DefaultVertexFormat.NEW_ENTITY;
            if (!model) return target;
            String texture = textureOf(type);
            int index = mesh.textures.indexOf(texture);
            if (index < 0 && mesh.textures.size() < 100) {
                index = mesh.textures.size();
                mesh.textures.add(texture);
            }
            return new Tee(target, mesh, (byte) Math.max(0, index));
        }
    }

    private record Tee(VertexConsumer target, Mesh mesh, byte texture) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            if (mesh.count >= MAX_VERTICES) return this;
            if ((mesh.count + 1) * STRIDE > mesh.data.length) mesh.data = Arrays.copyOf(mesh.data, mesh.data.length * 2);
            mesh.data[mesh.count * STRIDE] = x;
            mesh.data[mesh.count * STRIDE + 1] = y;
            mesh.data[mesh.count * STRIDE + 2] = z;
            if (mesh.count >= mesh.texture.length) mesh.texture = Arrays.copyOf(mesh.texture, mesh.texture.length * 2);
            mesh.texture[mesh.count] = texture;
            mesh.count++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            target.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            target.setUv(u, v);
            if (mesh.count > 0 && mesh.count <= MAX_VERTICES) {
                mesh.data[mesh.count * STRIDE - 2] = u;
                mesh.data[mesh.count * STRIDE - 1] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            target.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            target.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            target.setNormal(x, y, z);
            if (mesh.count > 0 && mesh.count <= MAX_VERTICES) {
                mesh.data[mesh.count * STRIDE - 5] = x;
                mesh.data[mesh.count * STRIDE - 4] = y;
                mesh.data[mesh.count * STRIDE - 3] = z;
            }
            return this;
        }
    }
}
