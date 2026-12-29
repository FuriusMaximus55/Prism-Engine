package com.furiusmax.prismengine.physics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * How a mast is dressed: the kind of sail it carries, its flag and the design of every piece of cloth
 *
 * @param style kind of sail
 * @param flagShape shape of the flag on top
 * @param streamers whether long banners hang from the ends of the yards
 * @param flag design of the flag and the streamers
 * @param sails design of each sail, from the lowest up and then the one abaft the mast
 */
public record SailLook(Style style, FlagShape flagShape, boolean streamers, Design flag, List<Design> sails) {
    /** Sails that can be told apart on a mast: four on yards and the one abaft */
    public static final int SAILS = 5;
    /** Slot of the sail abaft the mast */
    public static final int AFT = 4;

    /** Names of the colors of cloth */
    public static final String[] COLOR_NAMES = {"White", "Black", "Grey", "Red", "Crimson", "Orange", "Gold", "Green",
            "Dark green", "Sky blue", "Blue", "Navy", "Purple", "Brown"};
    private static final int[] COLORS = {0xF2F0EA, 0x1C1D22, 0x7A7D82, 0xB4231F, 0x6E1420, 0xD96A1C, 0xD9A52B, 0x3F8A36,
            0x1F4D2C, 0x6FB4DE, 0x2A52A8, 0x17244F, 0x68318F, 0x6B4526};
    /** Color index of canvas left as it is */
    public static final int NATURAL = -1;

    public enum Style {
        SQUARE, LATEEN, POINTED
    }

    public enum FlagShape {
        PENNANT, SWALLOWTAIL, BANNER
    }

    public enum Pattern {
        PLAIN, STRIPES, BANDS, CHECKS, HALVES, BORDER
    }

    public enum Emblem {
        NONE, CROSS, SKULL, FLEUR, FLEURS, ANCHOR, COMPASS
    }

    /**
     * The design of one piece of cloth
     *
     * @param color color index or {@link #NATURAL}
     * @param pattern how the second color is laid out
     * @param second color of the pattern
     * @param emblem picture in the middle
     * @param tint color of the emblem
     * @param torn whether it is in rags
     * @param image a texture used as it is instead of all the above, empty for none
     */
    public record Design(int color, Pattern pattern, int second, Emblem emblem, int tint, boolean torn, String image) {
        public static final Design CANVAS = new Design(NATURAL, Pattern.PLAIN, 3, Emblem.NONE, 3, false, "");
        public static final Design RED = new Design(3, Pattern.PLAIN, 0, Emblem.NONE, 0, false, "");

        public Design withColor(int value) {
            return new Design(value, pattern, second, emblem, tint, torn, image);
        }

        public Design withPattern(Pattern value) {
            return new Design(color, value, second, emblem, tint, torn, image);
        }

        public Design withSecond(int value) {
            return new Design(color, pattern, value, emblem, tint, torn, image);
        }

        public Design withEmblem(Emblem value) {
            return new Design(color, pattern, second, value, tint, torn, image);
        }

        public Design withTint(int value) {
            return new Design(color, pattern, second, emblem, value, torn, image);
        }

        public Design withTorn(boolean value) {
            return new Design(color, pattern, second, emblem, tint, value, image);
        }

        public Design withImage(String value) {
            return new Design(color, pattern, second, emblem, tint, torn, value);
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putByte("C", (byte) color);
            tag.putByte("P", (byte) pattern.ordinal());
            tag.putByte("S", (byte) second);
            tag.putByte("E", (byte) emblem.ordinal());
            tag.putByte("T", (byte) tint);
            tag.putBoolean("R", torn);
            if (!image.isEmpty()) tag.putString("I", image);
            return tag;
        }

        /** Anything out of range falls back, the data may come from a client */
        private static Design load(CompoundTag tag, Design fallback) {
            if (!tag.contains("C")) return fallback;
            String image = tag.getString("I");
            if (image.length() > 128 || ResourceLocation.tryParse(image) == null) image = "";
            return new Design(within(tag.getByte("C"), NATURAL), of(Pattern.values(), tag.getByte("P")),
                    within(tag.getByte("S"), 0), of(Emblem.values(), tag.getByte("E")), within(tag.getByte("T"), 0),
                    tag.getBoolean("R"), image);
        }

        private static int within(int color, int least) {
            return Math.max(least, Math.min(COLORS.length - 1, color));
        }
    }

    /** Plain canvas and a red pennant */
    public static final SailLook DEFAULT = new SailLook(Style.SQUARE, FlagShape.PENNANT, false, Design.RED,
            List.of(Design.CANVAS, Design.CANVAS, Design.CANVAS, Design.CANVAS, Design.CANVAS));

    /** @return the color of an index, 0xRRGGBB */
    public static int rgb(int color) {
        return COLORS[Math.max(0, Math.min(COLORS.length - 1, color))];
    }

    public Design sail(int slot) {
        return sails.get(Math.max(0, Math.min(SAILS - 1, slot)));
    }

    public SailLook withStyle(Style value) {
        return new SailLook(value, flagShape, streamers, flag, sails);
    }

    public SailLook withFlagShape(FlagShape value) {
        return new SailLook(style, value, streamers, flag, sails);
    }

    public SailLook withStreamers(boolean value) {
        return new SailLook(style, flagShape, value, flag, sails);
    }

    public SailLook withFlag(Design value) {
        return new SailLook(style, flagShape, streamers, value, sails);
    }

    public SailLook withSail(int slot, Design value) {
        List<Design> changed = new ArrayList<>(sails);
        changed.set(slot, value);
        return new SailLook(style, flagShape, streamers, flag, List.copyOf(changed));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Style", (byte) style.ordinal());
        tag.putByte("Shape", (byte) flagShape.ordinal());
        tag.putBoolean("Streamers", streamers);
        tag.put("Flag", flag.save());
        ListTag list = new ListTag();
        sails.forEach(design -> list.add(design.save()));
        tag.put("Sails", list);
        return tag;
    }

    public static SailLook load(CompoundTag tag) {
        ListTag list = tag.getList("Sails", Tag.TAG_COMPOUND);
        List<Design> sails = new ArrayList<>(SAILS);
        for (int i = 0; i < SAILS; i++) sails.add(Design.load(list.getCompound(i), Design.CANVAS));
        return new SailLook(of(Style.values(), tag.getByte("Style")), of(FlagShape.values(), tag.getByte("Shape")),
                tag.getBoolean("Streamers"), Design.load(tag.getCompound("Flag"), Design.RED), List.copyOf(sails));
    }

    private static <T> T of(T[] values, int index) {
        return values[index < 0 || index >= values.length ? 0 : index];
    }
}
