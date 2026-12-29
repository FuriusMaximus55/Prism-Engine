package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.MastBlock;
import com.furiusmax.prismengine.physics.MastEntity;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.SailLook;
import com.furiusmax.prismengine.physics.StructurePayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Menu of the core of an assembled ship: how each mast is dressed, and taking the ship apart
 */
public class ShipScreen extends Screen {
    /** A mast of the ship and how it is dressed as far as this screen knows */
    private static final class Mast {
        final BlockPos foot;
        final int height;
        SailLook look;

        Mast(BlockPos foot, int height, SailLook look) {
            this.foot = foot;
            this.height = height;
            this.look = look;
        }
    }

    private final int entity;
    private final BlockPos core;
    private final List<Mast> masts = new ArrayList<>();
    private int mast;
    private boolean everyMast;
    /** 0 is the flag, then the sails of the current mast */
    private int part = 1;

    private ShipScreen(PrismStructure ship, BlockPos core) {
        super(Component.literal("Ship"));
        entity = ship.getId();
        this.core = core;
        ship.cells().forEach((cell, state) -> {
            if (!(state.getBlock() instanceof MastBlock) || isMast(ship, cell.below())) return;
            int height = 1;
            while (isMast(ship, cell.above(height))) height++;
            if (height < MastBlock.SHORTEST) return;
            SailLook look = ship.visual(cell) instanceof MastEntity dressed ? dressed.look() : SailLook.DEFAULT;
            masts.add(new Mast(cell.immutable(), height, look));
        });
        // From the bow to the stern
        Direction bow = ship.rigging().bow;
        masts.sort((a, b) -> Integer.compare(
                b.foot.getX() * bow.getStepX() + b.foot.getZ() * bow.getStepZ(),
                a.foot.getX() * bow.getStepX() + a.foot.getZ() * bow.getStepZ()));
    }

    private static boolean isMast(PrismStructure ship, BlockPos cell) {
        var state = ship.cells().get(cell);
        return state != null && state.getBlock() instanceof MastBlock;
    }

    public static void open(StructurePayloads.CoreMenu message) {
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(message.entity()) instanceof PrismStructure ship) {
            mc.setScreen(new ShipScreen(ship, message.cell()));
        }
    }

    private Mast current() {
        return masts.get(Math.min(mast, masts.size() - 1));
    }

    /** @return slots of the sails the current mast shows, after the flag */
    private List<Integer> slots() {
        List<Integer> slots = new ArrayList<>();
        Mast now = current();
        if (now.look.style() != SailLook.Style.SQUARE) {
            slots.add(0);
        } else {
            for (int i = 0; i < MastBlock.yards(now.height).size(); i++) slots.add(i);
            // Only the mast furthest aft carries it
            if (now.height >= MastBlock.GAFF && mast == masts.size() - 1) slots.add(SailLook.AFT);
        }
        return slots;
    }

    private String partName() {
        if (part == 0) return "Flag";
        List<Integer> slots = slots();
        int slot = slots.get(part - 1);
        if (slot == SailLook.AFT) return "Aft sail";
        return slots.size() == 1 ? "Sail" : "Sail " + (slot + 1) + (slot == 0 ? " (lowest)" : "");
    }

    private SailLook.Design design() {
        SailLook look = current().look;
        return part == 0 ? look.flag() : look.sail(slots().get(part - 1));
    }

    @Override
    protected void init() {
        int left = width / 2 - 160, top = height / 2 - 110;
        if (masts.isEmpty()) {
            addRenderableWidget(Button.builder(Component.literal("Disassemble"), b -> disassemble())
                    .bounds(width / 2 - 100, top + 100, 200, 20).build());
            return;
        }
        part = Math.min(part, slots().size());
        int half = 100, right = left + 106;
        cycle(left, top + 16, 206, () -> "Mast " + (mast + 1) + " of " + masts.size() + " (height "
                + current().height + ")", step -> mast = Math.floorMod(mast + step, masts.size()));
        cycle(left, top + 38, half, () -> "Sails: " + name(current().look.style()),
                step -> apply(look -> look.withStyle(turn(SailLook.Style.values(), look.style(), step))));
        cycle(right, top + 38, half, () -> "Flag: " + name(current().look.flagShape()),
                step -> apply(look -> look.withFlagShape(turn(SailLook.FlagShape.values(), look.flagShape(), step))));
        cycle(left, top + 60, half, () -> "Banners: " + (current().look.streamers() ? "yes" : "no"),
                step -> apply(look -> look.withStreamers(!look.streamers())));
        cycle(right, top + 60, half, () -> "All masts: " + (everyMast ? "yes" : "no"), step -> everyMast = !everyMast);

        cycle(left, top + 88, 206, () -> "Editing: " + partName(),
                step -> part = Math.floorMod(part + step, slots().size() + 1));
        cycle(left, top + 110, half, () -> "Cloth: " + color(design().color()), step -> paint(
                d -> d.withColor(Math.floorMod(d.color() + 1 + step, SailLook.COLOR_NAMES.length + 1) - 1)));
        cycle(right, top + 110, half, () -> "Pattern: " + name(design().pattern()),
                step -> paint(d -> d.withPattern(turn(SailLook.Pattern.values(), d.pattern(), step))));
        cycle(left, top + 132, half, () -> "Second: " + color(design().second()),
                step -> paint(d -> d.withSecond(Math.floorMod(d.second() + step, SailLook.COLOR_NAMES.length))));
        cycle(right, top + 132, half, () -> "Emblem: " + name(design().emblem()),
                step -> paint(d -> d.withEmblem(turn(SailLook.Emblem.values(), d.emblem(), step))));
        cycle(left, top + 154, half, () -> "Emblem: " + color(design().tint()),
                step -> paint(d -> d.withTint(Math.floorMod(d.tint() + step, SailLook.COLOR_NAMES.length))));
        cycle(right, top + 154, half, () -> "Torn: " + (design().torn() ? "yes" : "no"),
                step -> paint(d -> d.withTorn(!d.torn())));
        List<String> images = SailTextures.images();
        if (!images.isEmpty()) {
            images.add(0, "");
            cycle(left, top + 176, 206, () -> design().image().isEmpty() ? "Image: none"
                            : "Image: " + design().image().substring(design().image().lastIndexOf('/') + 1),
                    step -> paint(d -> d.withImage(
                            images.get(Math.floorMod(images.indexOf(d.image()) + step, images.size())))));
        }
        addRenderableWidget(Button.builder(Component.literal("Disassemble"), b -> disassemble())
                .bounds(left, top + 200, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(right, top + 200, half, 20).build());
    }

    private interface Step {
        void by(int step);
    }

    /** A button that goes through its choices, backwards with shift held */
    private void cycle(int x, int y, int wide, Supplier<String> label, Step action) {
        addRenderableWidget(Button.builder(Component.literal(label.get()), b -> {
            action.by(hasShiftDown() ? -1 : 1);
            rebuildWidgets();
        }).bounds(x, y, wide, 20).build());
    }

    private static <T extends Enum<T>> T turn(T[] values, T now, int step) {
        return values[Math.floorMod(now.ordinal() + step, values.length)];
    }

    private static String name(Enum<?> value) {
        String text = value.name().toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String color(int color) {
        return color == SailLook.NATURAL ? "Canvas" : SailLook.COLOR_NAMES[color];
    }

    /** Changes the design of the part being edited, on every mast if asked for */
    private void paint(java.util.function.UnaryOperator<SailLook.Design> change) {
        SailLook.Design chosen = change.apply(design());
        if (part == 0) {
            apply(look -> look.withFlag(chosen));
        } else {
            int slot = slots().get(part - 1);
            apply(look -> look.withSail(slot, chosen));
        }
    }

    private void apply(java.util.function.UnaryOperator<SailLook> change) {
        for (Mast each : everyMast ? masts : List.of(current())) {
            each.look = change.apply(each.look);
            PacketDistributor.sendToServer(new StructurePayloads.Dress(entity, core, each.foot, each.look.save()));
        }
    }

    private void disassemble() {
        PacketDistributor.sendToServer(new StructurePayloads.Dress(entity, core, core, null));
        onClose();
    }

    @Override
    public void tick() {
        if (!(minecraft.level.getEntity(entity) instanceof PrismStructure)) onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = width / 2 - 160, top = height / 2 - 110;
        graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
        if (masts.isEmpty()) {
            graphics.drawCenteredString(font, "This ship has no masts to dress", width / 2, top + 70, 0xAAAAAA);
            return;
        }
        // The cloth being edited
        int x = left + 214, y = top + 88;
        var texture = SailTextures.of(design(), 1, 0.5f, 0.5f, 0.68f);
        graphics.fill(x - 1, y - 1, x + 107, y + 107, 0xFF000000);
        graphics.blit(texture, x, y, 106, 106, 0, 0, 256, 256, 256, 256);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
