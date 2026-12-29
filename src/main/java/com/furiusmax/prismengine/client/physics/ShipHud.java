package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.BraceBlock;
import com.furiusmax.prismengine.physics.MastBlock;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.Rigging;
import com.furiusmax.prismengine.physics.Wind;
import com.mojang.math.Axis;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * Instruments for whoever is at a helm or holds the ropes of a mast. The dial is seen from above with the bow up
 */
public final class ShipHud {
    private ShipHud() {}

    private static final int PANEL = 0xD0101A24, BRASS = 0xFFC9A24A, TEXT = 0xFFF1E9D2, FAINT = 0xFF8E9BA6;
    private static final int GOOD = 0xFF6FBF73, FAIR = 0xFFE0B84C, POOR = 0xFFD9694F, WIND = 0xFF7FD4E8;
    private static final int WIDTH = 232, HEIGHT = 92;

    public static void draw(GuiGraphics graphics, DeltaTracker delta) {
        var client = Minecraft.getInstance();
        PrismStructure ship = ClientHelm.controlled();
        if (ship == null || client.options.hideGui) return;
        Rigging rig = ship.rigging();
        Font font = client.font;
        int left = (graphics.guiWidth() - WIDTH) / 2, top = graphics.guiHeight() - HEIGHT - 62;
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.renderOutline(left, top, WIDTH, HEIGHT, BRASS);

        BlockPos foot = ClientHelm.seat();
        var station = ship.cells().get(foot);
        boolean brace = station != null && station.getBlock() instanceof BraceBlock;
        BlockPos mastFoot = brace ? Rigging.mastFor(foot, rig.masts.keySet()) : foot;
        Rigging.Mast held = mastFoot == null ? null : rig.masts.get(mastFoot);
        boolean ropes = held != null && station != null
                && (brace || station.getBlock() instanceof MastBlock);
        float heading = ship.heading() + rig.bow.toYRot();
        float wind = Mth.wrapDegrees(rig.windYaw - heading);
        dial(graphics, font, left + 40, top + 42, heading, wind, held != null ? held.angle : average(rig));

        int x = left + 82;
        graphics.drawString(font, String.format(Locale.ROOT, "%.1f kn", Math.abs(rig.speed) * 20 * 1.944f)
                + (rig.speed < -0.002f ? " astern" : ""), x, top + 6, TEXT);
        graphics.drawString(font, "Wind " + Math.round(rig.windStrength * 100) + "%", x, top + 17, WIND);
        graphics.drawString(font, point(Math.abs(wind)), x, top + 28, FAINT);
        boolean down = rig.anchors.values().stream().anyMatch(anchor -> anchor.down);
        if (down) graphics.drawString(font, "Anchor down", x, top + 39, FAIR);
        if (rig.water > 0.01f) {
            graphics.drawString(font, "Water " + Math.round(rig.water * 100) + "%", x, top + 50, POOR);
        }

        int right = left + 160;
        if (ropes) sail(graphics, font, right, top + 6, wind, held);
        else helm(graphics, font, right, top + 6, rig, wind);

        String keys = !ropes ? "A/D wheel  S row back  Sneak let go"
                : brace ? "W haul  S ease  Sneak let go" : "S lower  W raise  Sneak let go";
        graphics.drawCenteredString(font, keys, left + WIDTH / 2, top + HEIGHT - 12, FAINT);
    }

    private static float average(Rigging rig) {
        return (float) rig.masts.values().stream().mapToDouble(mast -> mast.angle).average().orElse(0);
    }

    /** Ship seen from above: where the wind goes, how the yard is set and where north is */
    private static void dial(GuiGraphics graphics, Font font, int x, int y, float heading, float wind, float yard) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            int px = x + (int) Math.round(Math.sin(a) * 32), py = y - (int) Math.round(Math.cos(a) * 32);
            graphics.fill(px, py, px + 1, py + 1, BRASS);
        }
        // North is compass degree 180 as entities count them
        double north = Math.toRadians(180 - heading);
        graphics.drawCenteredString(font, "N", x + (int) Math.round(Math.sin(north) * 27),
                y - (int) Math.round(Math.cos(north) * 27) - 4, TEXT);
        // Hull, pointed at the bow
        for (int row = -16; row <= 14; row++) {
            int half = row < -6 ? Math.max(0, (row + 16) / 2) : row > 9 ? 4 : 5;
            graphics.fill(x - half, y + row, x + half + 1, y + row + 1, 0xFF5B3F2A);
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 0.5f, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(yard));
        graphics.fill(-13, -2, 13, 0, TEXT);
        pose.popPose();
        // An arrow crossing the rim, blowing towards its head
        pose.pushPose();
        pose.translate(x + 0.5f, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(wind));
        graphics.fill(-1, -31, 1, -19, WIND);
        for (int i = 0; i < 5; i++) graphics.fill(-1 - i, -31 + i, 1 + i, -30 + i, WIND);
        graphics.fill(-1, 19, 1, 31, 0x807FD4E8);
        pose.popPose();
    }

    private static void helm(GuiGraphics graphics, Font font, int x, int y, Rigging rig, float wind) {
        graphics.drawString(font, "Wheel", x, y, FAINT);
        graphics.fill(x, y + 11, x + 62, y + 14, 0xFF33414D);
        graphics.fill(x + 30, y + 9, x + 32, y + 16, FAINT);
        int at = x + 31 + Math.round(rig.wheel / 540 * 30);
        graphics.fill(at - 2, y + 8, at + 2, y + 17, BRASS);
        graphics.drawString(font, "Sails", x, y + 22, FAINT);
        if (rig.masts.isEmpty()) {
            graphics.drawString(font, "none", x, y + 34, FAINT);
            return;
        }
        // One bar each, stern to bow, as tall as the sail is out and coloured by how well it draws
        var masts = rig.masts.entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<BlockPos, Rigging.Mast> e) ->
                e.getKey().getX() * rig.bow.getStepX() + e.getKey().getZ() * rig.bow.getStepZ())).limit(7).toList();
        int column = x;
        for (var entry : masts) {
            Rigging.Mast mast = entry.getValue();
            int tall = Math.round(mast.set * 28);
            graphics.fill(column, y + 33, column + 6, y + 61, 0xFF33414D);
            graphics.fill(column, y + 61 - tall, column + 6, y + 61, quality(wind, mast.angle));
            column += 9;
        }
    }

    private static void sail(GuiGraphics graphics, Font font, int x, int y, float wind, Rigging.Mast mast) {
        graphics.drawString(font, "Sail " + Math.round(mast.set * 100) + "%", x, y, TEXT);
        graphics.fill(x, y + 11, x + 62, y + 15, 0xFF33414D);
        graphics.fill(x, y + 11, x + Math.round(mast.set * 62), y + 15, BRASS);
        graphics.drawString(font, "Yard " + Math.abs(Math.round(mast.angle))
                + (mast.angle > 0.5f ? " right" : mast.angle < -0.5f ? " left" : ""), x, y + 22, TEXT);
        // The mark shows where the yard catches the most wind
        float best = Mth.clamp(wind / 2, -Rigging.YARD_LIMIT, Rigging.YARD_LIMIT);
        graphics.fill(x, y + 34, x + 62, y + 37, 0xFF33414D);
        int mark = x + 31 + Math.round(best / Rigging.YARD_LIMIT * 30);
        graphics.fill(mark - 1, y + 31, mark + 1, y + 40, GOOD);
        int at = x + 31 + Math.round(mast.angle / Rigging.YARD_LIMIT * 30);
        graphics.fill(at - 2, y + 33, at + 2, y + 38, TEXT);
        double catches = Math.max(0, Wind.catches(wind, mast.angle));
        graphics.drawString(font, "Catching " + Math.round(catches * 100) + "%", x, y + 46, quality(wind, mast.angle));
    }

    /** Green when the yard gets nearly all the wind allows */
    private static int quality(float wind, float angle) {
        double catches = Wind.catches(wind, angle);
        double best = Wind.catches(wind, Mth.clamp(wind / 2, -Rigging.YARD_LIMIT, Rigging.YARD_LIMIT));
        if (catches > 0.05 && catches >= best * 0.85) return GOOD;
        return catches > 0.05 && catches >= best * 0.5 ? FAIR : POOR;
    }

    /** @return name of the point of sail for a wind that blows that many degrees off the bow */
    private static String point(float off) {
        if (off < 25) return "Running";
        if (off < 70) return "Broad reach";
        if (off < 110) return "Beam reach";
        if (off < 150) return "Close hauled";
        return "Head to wind";
    }
}
