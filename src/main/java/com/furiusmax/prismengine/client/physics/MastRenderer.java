package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.MastBlock;
import com.furiusmax.prismengine.physics.MastEntity;
import com.furiusmax.prismengine.physics.SailLook;
import com.furiusmax.prismengine.physics.ShipShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/**
 * The yard, square sail, ropes and pennant of a mast
 */
public class MastRenderer implements BlockEntityRenderer<MastEntity> {
    private static final ResourceLocation YARD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
    private static final ResourceLocation ROPE = ResourceLocation.withDefaultNamespace("textures/block/stripped_oak_log.png");
    private static final int ACROSS = 14, DOWN = 12;
    /** Distance of the sail ahead of the middle of the mast */
    private static final float AHEAD = 0.34f;

    @Override
    public void render(MastEntity mast, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        var level = mast.getLevel();
        BlockPos pos = mast.getBlockPos();
        // While building only, a structure draws its own with what its sail is doing
        if (level == null || level.getBlockEntity(pos) != mast
                || level.getBlockState(pos.below()).getBlock() instanceof MastBlock) return;
        int height = 1;
        while (level.getBlockState(pos.above(height)).getBlock() instanceof MastBlock) height++;
        draw(pose, buffers, height, mast.getBlockState().getValue(MastBlock.FACING), 0, 0, 0, Float.NaN, 0.3f,
                level.getGameTime() % 24000 + partialTick, light, List.of(), SoftRope.of(mast, pos), null,
                mast.look());
    }

    /**
     * Draws from the corner of the lowest piece of a mast
     *
     * @param bow way the ship points, in cells
     * @param angle turn of the yard, positive to the right
     * @param set share of the sail that is out
     * @param fill how the wind takes it, negative when backed against the mast
     * @param downwind where the pennant points, compass degrees in cells, {@link Float#NaN} for none
     * @param time for the cloth to stir
     * @param braces offset of each brace from the middle of the foot and its side, 1 to starboard
     * @param strength how hard the wind blows, 0 to 1
     * @param ropes the ropes of this mast
     * @param gaff the room for a sail abaft the mast, {@code null} where there is none
     * @param look how the mast is dressed
     */
    static void draw(PoseStack pose, MultiBufferSource buffers, int height, Direction bow, float angle, float set,
                     float fill, float downwind, float strength, float time, int light, List<float[]> braces,
                     SoftRope.Set ropes, ShipShape.Gaff gaff, SailLook look) {
        if (height < MastBlock.SHORTEST) return;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        if (!Float.isNaN(downwind)) flag(pose, buffers, height, downwind, time, light, look);
        if (look.style() != SailLook.Style.SQUARE) {
            fore(pose, buffers, height, bow, set, downwind, strength, time, light, braces, ropes, gaff, look);
            pose.popPose();
            return;
        }
        List<Cloth> sails = new java.util.ArrayList<>();
        // +Z is where the sails face, they hang in front of the mast and fill that way
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-(bow.toYRot() + angle)));
        // With a gaff sail the square ones stay above it, so neither goes through the other
        float bottom = gaff == null ? 0 : gaff.peak() + 0.35f;
        int tier = 0;
        for (MastBlock.Yard yard : gaff == null ? MastBlock.yards(height) : MastBlock.yards(height, bottom)) {
            float half = yard.width() / 2, top = yard.top();
            VertexConsumer wood = buffers.getBuffer(RenderType.entityCutout(YARD));
            // The yard, thinner towards its ends, and the band that holds it to the mast
            HelmRenderer.box(pose, wood, -half * 0.5f, top, AHEAD - 0.13f, half * 0.5f, top + 0.2f, AHEAD + 0.07f,
                    light, OverlayTexture.NO_OVERLAY);
            for (int side = -1; side <= 1; side += 2) {
                HelmRenderer.box(pose, wood, Math.min(side * half * 0.5f, side * (half + 0.35f)), top + 0.04f,
                        AHEAD - 0.09f, Math.max(side * half * 0.5f, side * (half + 0.35f)), top + 0.16f,
                        AHEAD + 0.03f, light, OverlayTexture.NO_OVERLAY);
            }
            HelmRenderer.box(pose, wood, -0.22f, top - 0.04f, -0.22f, 0.22f, top + 0.24f, AHEAD - 0.1f, light,
                    OverlayTexture.NO_OVERLAY);

            Cloth shape = new Cloth(half, top, yard.drop() * set, set, fill, time);
            sails.add(shape);
            // Painted for the whole drop, so it does not change while the sail goes up and down
            SailLook.Design design = look.sail(tier++);
            if (shape.drop() < 0.05f) {
                furled(pose, cloth(buffers, plain(design), 1, 0.5f, 0.5f, 0.5f), half, top, light);
            } else {
                sail(pose, cloth(buffers, design, yard.width() / yard.drop(), 0.5f, 0.48f, 0.68f), shape, light);
            }
            if (look.streamers()) {
                for (int side = -1; side <= 1; side += 2) {
                    streamer(pose, buffers, new Vector3f(side * (half + 0.3f), top + 0.05f, AHEAD),
                            Math.min(3.5f, 1 + yard.drop() * 0.5f), time + side, light, look.flag());
                }
            }
        }
        pose.popPose();

        rigging(pose, buffers, bow, angle, sails, bottom, downwind, strength, time, light, braces, ropes);
        if (gaff != null) {
            gaff(pose, buffers, height, gaff, bow, set, downwind, strength, time, light, ropes,
                    look.sail(SailLook.AFT));
        }
        pose.popPose();
    }

    /**
     * The fore and aft sail abaft the mast, between a boom and a gaff. It swings over to the side away from the wind
     * and lies nearer the middle of the ship the further ahead the wind is
     */
    private static void gaff(PoseStack pose, MultiBufferSource buffers, int height, ShipShape.Gaff gaff,
                             Direction bow, float set,
                             float downwind, float strength, float time, int light, SoftRope.Set ropes,
                             SailLook.Design design) {
        // Where the wind blows to from the bow, positive to starboard
        float off = Float.isNaN(downwind) ? 0 : Mth.wrapDegrees(downwind - bow.toYRot());
        // Dead before or dead against the wind it stays on the side it was
        int side = Math.abs(off) < 12 || Math.abs(off) > 168 ? ropes.boomSide() : off > 0 ? 1 : -1;
        float swing = ropes.boom(side * Math.max(6, 65 - Math.abs(off) * 0.35f));
        float sin = (float) Math.sin(Math.toRadians(swing)), cos = (float) Math.cos(Math.toRadians(swing));
        // Aft, turned towards starboard which here is -X
        Vector3f aft = new Vector3f(-sin, 0, -cos);
        float length = gaff.length(), low = gaff.low();
        // The gaff is hoisted a bit over half way up, and cocked up from there to the peak
        float hoist = (gaff.peak() - low) * 0.55f;
        float spar = Math.min(length * 0.7f, (gaff.peak() - low - hoist) / (float) Math.sin(Math.toRadians(40)));
        float rise = (float) Math.toRadians(40 * set);
        Vector3f tack = new Vector3f(aft).mul(0.25f).add(0, low, 0);
        Vector3f clew = new Vector3f(aft).mul(length).add(0, low, 0);
        Vector3f throat = new Vector3f(aft).mul(0.25f).add(0, low + 0.3f + (hoist - 0.3f) * set, 0);
        Vector3f peak = new Vector3f(aft).mul((float) Math.cos(rise) * spar).add(throat)
                .add(0, (float) Math.sin(rise) * spar, 0);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bow.toYRot()));
        VertexConsumer wood = buffers.getBuffer(RenderType.entityCutout(YARD));
        line(pose, wood, 0, low, 0, clew.x, clew.y, clew.z, 0.09f, light);
        line(pose, wood, 0, throat.y, 0, peak.x, peak.y, peak.z, 0.07f, light);
        float aspect = length / Math.max(1, gaff.peak() - low);
        VertexConsumer cloth = set < 0.03f ? cloth(buffers, plain(design), 1, 0.5f, 0.5f, 0.5f)
                : cloth(buffers, design, aspect, 0.55f, 0.55f, 0.5f);
        if (set < 0.03f) {
            line(pose, cloth, tack.x, tack.y + 0.16f, tack.z, clew.x * 0.92f, clew.y + 0.16f, clew.z * 0.92f, 0.13f,
                    light);
        } else {
            // It bellies to the side the wind goes
            Vector3f out = new Vector3f(aft.z, 0, -aft.x);
            float blows = (float) Math.toRadians(Float.isNaN(downwind) ? 0 : downwind - bow.toYRot());
            float push = -(float) Math.sin(blows) * out.x + (float) Math.cos(blows) * out.z;
            float depth = Math.min(1.2f, length * 0.16f) * (0.3f + 0.7f * strength) * set * (push < 0 ? -1 : 1);
            int parts = 8;
            Vector3f[][] points = new Vector3f[parts + 1][parts + 1];
            for (int i = 0; i <= parts; i++) {
                float u = i / (float) parts;
                Vector3f head = new Vector3f(throat).lerp(peak, u), foot = new Vector3f(tack).lerp(clew, u);
                for (int j = 0; j <= parts; j++) {
                    float v = j / (float) parts;
                    float belly = (float) (Math.sin(Math.PI * u) * Math.sin(Math.PI * (0.05 + 0.9 * v)));
                    float stir = 1 + 0.06f * (float) Math.sin(time * 0.1f + u * 5);
                    points[i][j] = new Vector3f(head).lerp(foot, v)
                            .add(new Vector3f(out).mul(depth * belly * stir));
                }
            }
            sheet(pose, cloth, points, light);
        }
        VertexConsumer rope = buffers.getBuffer(RenderType.entityCutout(ROPE));
        Vector3f head = new Vector3f(0, Math.min(height - 0.2f, throat.y + 3), 0);
        ropes.draw(38, pose, rope, peak, head, 0.03f, new Vector3f(), time, light);
        // Made fast on the mast under the boom, clear of whatever is on deck
        Vector3f cleat = new Vector3f(0, low - 0.4f, -0.2f);
        ropes.draw(39, pose, rope, clew, cleat, clew.distance(cleat) * 0.02f, new Vector3f(), time, light);
        pose.popPose();
    }

    /**
     * The shape of the sail at one moment. The cloth and the ropes tied to it take their points from here, so they
     * always meet
     */
    private record Cloth(float half, float top, float drop, float set, float fill, float time) {
        /**
         * @param u across, from 0 to 1
         * @param v down, from the yard at 0 to the foot at 1
         * @return the point of the cloth, with the sail facing +Z
         */
        Vector3f point(float u, float v) {
            float depth = Math.min(2.2f, half * 0.34f) * Math.min(1, set * 1.4f);
            // A sail that does not catch the wind shakes
            float luff = Math.max(0, 0.35f - Math.abs(fill)) * 0.35f * Math.min(1, set * 2);
            float side = u * 2 - 1;
            // Narrower at the head than at the foot, and the foot curves up between its corners
            float x = side * half * (0.92f + 0.08f * v);
            float y = top - drop * v + (float) Math.sin(Math.PI * u) * drop * 0.09f * v * v;
            float belly = (float) (Math.pow(Math.max(0, Math.sin(Math.PI * (0.04 + 0.92 * u))), 0.7)
                    * Math.sin(Math.PI * (0.82 * v)));
            float shake = luff * v * (float) Math.sin(time * 0.3f + u * 11 + v * 5);
            // The free corners work in the wind even when the sail is full
            float tug = 0.05f * v * v * Math.abs(side) * set * (float) Math.sin(time * 0.21f + side * 2);
            float z = AHEAD + 0.04f + depth * fill * belly * (0.95f + 0.05f * (float) Math.sin(time * 0.08f + u * 3))
                    + shake + tug + 0.035f * belly * (float) Math.sin(u * Math.PI * 8);
            return new Vector3f(x, y + tug * 0.5f, z);
        }
    }

    /** Rolled up on the yard, bulging between the ties */
    private static void furled(PoseStack pose, VertexConsumer cloth, float half, float top, int light) {
        int bundles = Math.max(3, Math.round(half));
        float step = half * 2 / bundles;
        for (int i = 0; i < bundles; i++) {
            float x = -half + step * i;
            float sag = 0.22f + 0.07f * (i % 2);
            HelmRenderer.box(pose, cloth, x + 0.1f, top - sag, AHEAD - 0.14f, x + step - 0.1f, top + 0.02f,
                    AHEAD + 0.14f, light, OverlayTexture.NO_OVERLAY);
            HelmRenderer.box(pose, cloth, x, top - 0.16f, AHEAD - 0.1f, x + 0.1f, top + 0.02f, AHEAD + 0.1f, light,
                    OverlayTexture.NO_OVERLAY);
        }
    }

    private static void sail(PoseStack pose, VertexConsumer cloth, Cloth shape, int light) {
        Vector3f[][] points = new Vector3f[ACROSS + 1][DOWN + 1];
        for (int i = 0; i <= ACROSS; i++) {
            for (int j = 0; j <= DOWN; j++) points[i][j] = shape.point(i / (float) ACROSS, j / (float) DOWN);
        }
        sheet(pose, cloth, points, light);
    }

    /** Draws cloth over a grid of points */
    private static void sheet(PoseStack pose, VertexConsumer cloth, Vector3f[][] points, int light) {
        sheet(pose, cloth, points, null, light);
    }

    /** @param uv where each point is on the texture, {@code null} to spread it over the grid */
    private static void sheet(PoseStack pose, VertexConsumer cloth, Vector3f[][] points, float[][][] uv, int light) {
        int across = points.length - 1, down = points[0].length - 1;
        var last = pose.last();
        for (int i = 0; i < across; i++) {
            for (int j = 0; j < down; j++) {
                int[][] corners = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int[] c : corners) {
                    Vector3f point = points[c[0]][c[1]];
                    Vector3f right = new Vector3f(points[Math.min(across, c[0] + 1)][c[1]])
                            .sub(points[Math.max(0, c[0] - 1)][c[1]]);
                    Vector3f fall = new Vector3f(points[c[0]][Math.min(down, c[1] + 1)])
                            .sub(points[c[0]][Math.max(0, c[1] - 1)]);
                    Vector3f normal = fall.cross(right).normalize();
                    cloth.addVertex(last, point.x, point.y, point.z).setColor(255, 255, 255, 255)
                            .setUv(uv == null ? c[0] / (float) across : uv[c[0]][c[1]][0],
                                    uv == null ? c[1] / (float) down : uv[c[0]][c[1]][1]).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(last, normal.x, normal.y, normal.z);
                }
            }
        }
    }

    /**
     * Every rope of the mast. They are worked out without the turn of the yard, as the cleats and braces stay put
     * while it swings
     */
    private static void rigging(PoseStack pose, MultiBufferSource buffers, Direction bow, float angle,
                                List<Cloth> sails, float bottom, float downwind, float strength, float time, int light,
                                List<float[]> braces, SoftRope.Set ropes) {
        float turn = (float) -Math.toRadians(bow.toYRot() + angle);
        float deck = (float) -Math.toRadians(bow.toYRot());
        Vector3f wind = new Vector3f();
        if (!Float.isNaN(downwind)) {
            float to = (float) Math.toRadians(downwind);
            wind.set(-(float) Math.sin(to), 0, (float) Math.cos(to)).mul(0.02f + 0.1f * strength);
        }
        ropes.frame(time);
        VertexConsumer rope = buffers.getBuffer(RenderType.entityCutout(ROPE));
        int slot = 0;
        for (int tier = 0; tier < sails.size(); tier++) {
            Cloth shape = sails.get(tier);
            float half = shape.half(), top = shape.top();
            for (int side = -1; side <= 1; side += 2) {
                Vector3f tip = new Vector3f(side * (half + 0.3f), top + 0.1f, AHEAD).rotateY(turn);
                // Lift, from the end of the yard up to the mast
                ropes.draw(slot++, pose, rope, tip, new Vector3f(0, top + 1.1f, 0), 0.03f, wind, time, light);
                Vector3f corner = (shape.drop() < 0.05f ? new Vector3f(side * half, top - 0.2f, AHEAD)
                        : shape.point(side < 0 ? 0 : 1, 1)).rotateY(turn);
                // Sheet: the lowest sail is tied down to the deck, the others to the yard below
                // Over a gaff sail they are made fast up the mast instead of down on deck
                Vector3f end = tier == 0 ? new Vector3f(side * 0.34f, bottom > 0 ? bottom - 0.2f : 1.05f, 0.1f)
                        .rotateY(deck)
                        : new Vector3f(side * (sails.get(tier - 1).half() + 0.2f), sails.get(tier - 1).top() + 0.15f,
                                AHEAD).rotateY(turn);
                ropes.draw(slot++, pose, rope, corner, end, corner.distance(end) * 0.025f, wind, time, light);
            }
        }
        // Braces, to the two lowest yards
        for (float[] brace : braces) {
            for (int tier = 0; tier < Math.min(2, sails.size()) && slot < 38; tier++) {
                Cloth shape = sails.get(tier);
                // In the frame of the sail starboard is towards -X
                Vector3f tip = new Vector3f(-brace[3] * (shape.half() + 0.3f), shape.top() + 0.1f, AHEAD).rotateY(turn);
                Vector3f bitts = new Vector3f(brace[0], brace[1], brace[2]);
                ropes.draw(slot++, pose, rope, tip, bitts, tip.distance(bitts) * 0.025f, wind, time, light);
            }
        }
        // The cleats and the coil of rope at hand
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bow.toYRot()));
        VertexConsumer wood = buffers.getBuffer(RenderType.entityCutout(YARD));
        for (int side = -1; side <= 1; side += 2) {
            HelmRenderer.box(pose, wood, side * 0.34f - 0.05f, 0.75f, -0.1f, side * 0.34f + 0.05f, 1.2f, 0.14f,
                    light, OverlayTexture.NO_OVERLAY);
        }
        rope = buffers.getBuffer(RenderType.entityCutout(ROPE));
        HelmRenderer.box(pose, rope, -0.3f, 0.55f, 0.19f, 0.3f, 0.95f, 0.26f, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** A thin beam between two points */
    static void line(PoseStack pose, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1,
                     float thick, int light) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 0.01f) return;
        pose.pushPose();
        pose.translate(x0, y0, z0);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, dx / length, dy / length, dz / length));
        HelmRenderer.box(pose, out, -thick, 0, -thick, thick, length, thick, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static VertexConsumer cloth(MultiBufferSource buffers, SailLook.Design design, float aspect, float x,
                                        float y, float size) {
        return buffers.getBuffer(RenderType.entityCutoutNoCull(SailTextures.of(design, aspect, x, y, size)));
    }

    /** The same cloth without its picture, for when it is rolled up */
    private static SailLook.Design plain(SailLook.Design design) {
        return design.withEmblem(SailLook.Emblem.NONE).withTorn(false).withPattern(SailLook.Pattern.PLAIN);
    }

    /** The flag on top of the mast, which shows the wind. Larger on a taller mast */
    private static void flag(PoseStack pose, MultiBufferSource buffers, int height, float downwind, float time,
                             int light, SailLook look) {
        float scale = Mth.clamp(height / 10f, 1, 2);
        pose.pushPose();
        pose.translate(0, height, 0);
        HelmRenderer.box(pose, buffers.getBuffer(RenderType.entityCutout(YARD)), -0.04f, 0, -0.04f, 0.04f,
                0.9f * scale, 0.04f, light, OverlayTexture.NO_OVERLAY);
        pose.translate(0, 0.72f * scale, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-downwind));
        pose.scale(scale, scale, scale);
        SailLook.FlagShape kind = look.flagShape();
        float length = kind == SailLook.FlagShape.BANNER ? 1.25f : 1.5f;
        float tall = kind == SailLook.FlagShape.PENNANT ? 0.22f : kind == SailLook.FlagShape.BANNER ? 0.4f : 0.3f;
        VertexConsumer flag = cloth(buffers, look.flag(), length / (tall * 2),
                kind == SailLook.FlagShape.BANNER ? 0.5f : 0.3f, 0.5f, kind == SailLook.FlagShape.PENNANT ? 0.6f : 0.75f);
        // A swallowtail is two tails that part towards the end
        int tails = kind == SailLook.FlagShape.SWALLOWTAIL ? 2 : 1;
        int parts = 10;
        for (int tail = 0; tail < tails; tail++) {
            Vector3f[][] points = new Vector3f[parts + 1][2];
            float[][][] uv = new float[parts + 1][2][];
            for (int i = 0; i <= parts; i++) {
                float along = i / (float) parts;
                float wave = (float) Math.sin(time * 0.25f - i * 0.6f) * 0.14f * along;
                float high = kind == SailLook.FlagShape.PENNANT ? tall * (1 - along * 0.88f) : tall;
                float top = high, bottom = -high;
                if (tails == 2) {
                    float notch = high * Math.max(0, along - 0.55f) / 0.45f * 0.75f;
                    if (tail == 0) bottom = notch;
                    else top = -notch;
                }
                points[i][0] = new Vector3f(wave, top, along * length);
                points[i][1] = new Vector3f(wave, bottom, along * length);
                uv[i][0] = new float[]{along, 0.5f - top / (tall * 2)};
                uv[i][1] = new float[]{along, 0.5f - bottom / (tall * 2)};
            }
            sheet(pose, flag, points, uv, light);
        }
        pose.popPose();
    }

    /** A long banner that hangs from a point and ends in a tip */
    private static void streamer(PoseStack pose, MultiBufferSource buffers, Vector3f from, float length, float time,
                                 int light, SailLook.Design design) {
        VertexConsumer out = cloth(buffers, design, 0.6f / length, 0.5f, 0.25f, 0.3f);
        int parts = 8;
        Vector3f[][] points = new Vector3f[parts + 1][2];
        for (int i = 0; i <= parts; i++) {
            float down = i / (float) parts;
            float half = 0.3f * (down < 0.7f ? 1 - down * 0.25f : 0.825f * (1 - down) / 0.3f);
            float wave = (float) Math.sin(time * 0.17f - i * 0.6f) * 0.16f * down;
            points[i][0] = new Vector3f(from.x - half, from.y - down * length, from.z + wave);
            points[i][1] = new Vector3f(from.x + half, from.y - down * length, from.z + wave);
        }
        float[][][] uv = new float[parts + 1][2][];
        for (int i = 0; i <= parts; i++) {
            uv[i][0] = new float[]{0, i / (float) parts};
            uv[i][1] = new float[]{1, i / (float) parts};
        }
        sheet(pose, out, points, uv, light);
    }

    /**
     * The fore and aft sails: a lateen hung from one long slanted yard, or a tall pointed one abaft the mast. Both
     * swing over to the side away from the wind, like the gaff sail
     */
    private static void fore(PoseStack pose, MultiBufferSource buffers, int height, Direction bow, float set,
                             float downwind, float strength, float time, int light, List<float[]> braces,
                             SoftRope.Set ropes, ShipShape.Gaff room, SailLook look) {
        ropes.frame(time);
        float off = Float.isNaN(downwind) ? 0 : Mth.wrapDegrees(downwind - bow.toYRot());
        int side = Math.abs(off) < 12 || Math.abs(off) > 168 ? ropes.boomSide() : off > 0 ? 1 : -1;
        float swing = ropes.boom(side * Math.max(8, 70 - Math.abs(off) * 0.35f));
        float sin = (float) Math.sin(Math.toRadians(swing)), cos = (float) Math.cos(Math.toRadians(swing));
        Vector3f aft = new Vector3f(-sin, 0, -cos);
        Vector3f out = new Vector3f(aft.z, 0, -aft.x);
        boolean lateen = look.style() == SailLook.Style.LATEEN;
        float low = Math.max(2.2f, Math.max(height * 0.22f, room == null ? 0 : room.low()));
        float reach = MastBlock.sailWidth(height) * 0.5f;

        // The corners: along the spar from a to b, and the free one c. All in heights and distances abaft the mast
        float aAlong, aUp, bAlong, bUp, cAlong, cUp;
        if (lateen) {
            aAlong = -reach * 0.95f;
            aUp = low;
            bAlong = reach * 0.85f;
            bUp = height * 1.12f + 0.5f;
            cAlong = reach * 0.9f;
            cUp = low + 0.2f;
        } else {
            aAlong = 0.25f;
            aUp = low;
            bAlong = 0.25f;
            bUp = height - 0.4f;
            cAlong = Math.min(MastBlock.boom(height), room == null ? Float.MAX_VALUE : room.length());
            cUp = low;
        }
        // Where the whole sail lies on its texture, taken when fully set so it does not slide while hoisting
        float left = Math.min(aAlong, cAlong), wide = Math.max(bAlong, cAlong) - left;
        float bottom = Math.min(aUp, cUp), tall = Math.max(1, bUp - bottom);
        float midX = ((aAlong + bAlong + cAlong) / 3 - left) / wide;
        float midY = (bUp - (aUp + bUp + cUp) / 3) / tall;

        Vector3f a = new Vector3f(aft).mul(aAlong).add(0, aUp, 0);
        Vector3f b = new Vector3f(aft).mul(bAlong).add(0, bUp, 0);
        Vector3f c = new Vector3f(aft).mul(cAlong).add(0, cUp, 0);
        // The yard of a lateen passes beside the mast
        if (lateen) {
            Vector3f beside = new Vector3f(out).mul(0.28f);
            a.add(beside);
            b.add(beside);
        }

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bow.toYRot()));
        VertexConsumer wood = buffers.getBuffer(RenderType.entityCutout(YARD));
        line(pose, wood, a.x, a.y, a.z, b.x, b.y, b.z, lateen ? 0.11f : 0.05f, light);
        if (!lateen) line(pose, wood, 0, cUp, 0, c.x, c.y, c.z, 0.09f, light);

        SailLook.Design design = look.sail(0);
        if (set < 0.03f) {
            VertexConsumer rolled = cloth(buffers, plain(design), 1, 0.5f, 0.5f, 0.5f);
            Vector3f from = lateen ? a : new Vector3f(a).add(0, 0.18f, 0);
            Vector3f to = lateen ? b : new Vector3f(c).add(0, 0.18f, 0);
            line(pose, rolled, from.x, from.y - 0.1f, from.z, to.x, to.y - 0.1f, to.z, lateen ? 0.19f : 0.14f, light);
        } else {
            float blows = (float) Math.toRadians(Float.isNaN(downwind) ? 0 : off);
            float push = -(float) Math.sin(blows) * out.x + (float) Math.cos(blows) * out.z;
            float depth = Math.min(2, reach * 0.3f) * (0.3f + 0.7f * strength) * set * (push < 0 ? -1 : 1);
            int across = 14, down = 10;
            Vector3f[][] points = new Vector3f[across + 1][down + 1];
            float[][][] uv = new float[across + 1][down + 1][];
            for (int i = 0; i <= across; i++) {
                float u = i / (float) across;
                for (int j = 0; j <= down; j++) {
                    float v = j / (float) down;
                    float along, up;
                    Vector3f point;
                    if (lateen) {
                        // Hangs from the yard: down to the free corner for most of it, then up to the high end
                        float k = 0.62f;
                        float edge = u < k ? u / k : (u - k) / (1 - k);
                        Vector3f foot = u < k ? new Vector3f(a).lerp(c, edge) : new Vector3f(c).lerp(b, edge);
                        float footAlong = u < k ? Mth.lerp(edge, aAlong, cAlong) : Mth.lerp(edge, cAlong, bAlong);
                        float footUp = u < k ? Mth.lerp(edge, aUp, cUp) : Mth.lerp(edge, cUp, bUp);
                        point = new Vector3f(a).lerp(b, u).lerp(foot, v * set);
                        along = Mth.lerp(v * set, Mth.lerp(u, aAlong, bAlong), footAlong);
                        up = Mth.lerp(v * set, Mth.lerp(u, aUp, bUp), footUp);
                    } else {
                        // Hoisted up the mast, v goes from the mast to the free edge
                        float high = u * set;
                        point = new Vector3f(a).lerp(b, high).lerp(new Vector3f(c).lerp(b, high), v);
                        along = Mth.lerp(v, Mth.lerp(high, aAlong, bAlong), Mth.lerp(high, cAlong, bAlong));
                        up = Mth.lerp(v, Mth.lerp(high, aUp, bUp), Mth.lerp(high, cUp, bUp));
                    }
                    float belly = lateen ? (float) (Math.sin(Math.PI * u) * Math.sin(Math.PI * v * 0.92))
                            : (float) (Math.sin(Math.PI * v) * Math.sin(Math.PI * (0.06 + 0.9 * u)));
                    float stir = 1 + 0.06f * (float) Math.sin(time * 0.1f + u * 5 + v * 3);
                    points[i][j] = point.add(new Vector3f(out).mul(depth * belly * stir));
                    uv[i][j] = new float[]{(along - left) / wide, (bUp - up) / tall};
                }
            }
            sheet(pose, cloth(buffers, design, wide / tall, midX, midY, 0.42f), points, uv, light);
        }

        VertexConsumer rope = buffers.getBuffer(RenderType.entityCutout(ROPE));
        Vector3f head = new Vector3f(0, height - 0.15f, 0);
        Vector3f cleat = new Vector3f(0, 1.05f, -0.34f);
        Vector3f wind = new Vector3f();
        if (lateen) ropes.draw(36, pose, rope, b, head, 0.03f, wind, time, light);
        ropes.draw(37, pose, rope, set < 0.03f ? a : c, cleat, c.distance(cleat) * 0.02f, wind, time, light);
        pose.popPose();

        // Braces are kept in the frame of the ship without its bow turned in
        float deck = (float) -Math.toRadians(bow.toYRot());
        int slot = 0;
        for (float[] brace : braces) {
            if (slot >= 30) break;
            Vector3f bitts = new Vector3f(brace[0], brace[1], brace[2]);
            Vector3f tip = new Vector3f(lateen ? a : c).rotateY(deck);
            ropes.draw(slot++, pose, rope, tip, bitts, tip.distance(bitts) * 0.025f, wind, time, light);
        }
        if (look.streamers()) streamer(pose, buffers, new Vector3f(b).rotateY(deck), 3, time, light, look.flag());
    }

    @Override
    public AABB getRenderBoundingBox(MastEntity mast) {
        return new AABB(mast.getBlockPos()).inflate(12, 28, 12);
    }
}
