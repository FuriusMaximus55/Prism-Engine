package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.AssemblyCoreEntity;
import com.furiusmax.prismengine.physics.StructurePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Settings of an assembly core: how far it reaches to each side, water and the outline
 */
public class CoreScreen extends Screen {
    private static final Direction[] ORDER = {Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN,
            Direction.SOUTH, Direction.NORTH};
    private static final String[] NAMES = {"East (+X)", "West (-X)", "Up (+Y)", "Down (-Y)", "South (+Z)",
            "North (-Z)"};

    private final BlockPos pos;
    private final int[] range = new int[6];
    private final int[] seen = new int[6];
    private boolean water, outline;

    private CoreScreen(AssemblyCoreEntity core) {
        super(Component.literal("Assembly Core"));
        pos = core.getBlockPos();
        for (Direction side : Direction.values()) {
            range[side.ordinal()] = seen[side.ordinal()] = core.range(side);
        }
        water = core.water();
        outline = core.outline();
    }

    /** Opens the screen of the core at a position */
    public static void open(BlockPos pos) {
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof AssemblyCoreEntity core) {
            mc.setScreen(new CoreScreen(core));
        }
    }

    @Override
    protected void init() {
        int left = width / 2 - 100, top = height / 2 - 92;
        for (int i = 0; i < ORDER.length; i++) {
            int side = ORDER[i].ordinal(), y = top + 14 + i * 22;
            addRenderableWidget(Button.builder(Component.literal("-"), b -> change(side, -1))
                    .bounds(left + 100, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> change(side, 1))
                    .bounds(left + 160, y, 20, 20).build());
        }
        addRenderableWidget(Button.builder(waterLabel(), b -> {
            water = !water;
            b.setMessage(waterLabel());
            send(false);
        }).bounds(left, top + 150, 98, 20).build());
        addRenderableWidget(Button.builder(outlineLabel(), b -> {
            outline = !outline;
            b.setMessage(outlineLabel());
            send(false);
        }).bounds(left + 102, top + 150, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Assemble"), b -> {
            send(true);
            onClose();
        }).bounds(left, top + 174, 200, 20).build());
    }

    private Component waterLabel() {
        return Component.literal("Take water: " + (water ? "yes" : "no"));
    }

    private Component outlineLabel() {
        return Component.literal("Show area: " + (outline ? "yes" : "no"));
    }

    /** Shift steps five at a time */
    private void change(int side, int by) {
        range[side] = Math.max(0, range[side] + (hasShiftDown() ? by * 5 : by));
        send(false);
    }

    private void send(boolean assemble) {
        PacketDistributor.sendToServer(new StructurePayloads.Core(pos, range.clone(), water, outline, assemble));
    }

    @Override
    public void tick() {
        // The server has the last word, it applies the limits of its config
        if (minecraft.level.getBlockEntity(pos) instanceof AssemblyCoreEntity core) {
            for (Direction side : Direction.values()) {
                // Only what the server changed, so quick clicks are not undone by older values
                if (core.range(side) == seen[side.ordinal()]) continue;
                range[side.ordinal()] = seen[side.ordinal()] = core.range(side);
            }
        } else {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = width / 2 - 100, top = height / 2 - 92;
        graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
        for (int i = 0; i < ORDER.length; i++) {
            int y = top + 20 + i * 22;
            graphics.drawString(font, NAMES[i], left, y, 0xFFFFFF);
            graphics.drawCenteredString(font, Integer.toString(range[ORDER[i].ordinal()]), left + 140, y, 0xFFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
