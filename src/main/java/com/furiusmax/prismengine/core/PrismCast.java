package com.furiusmax.prismengine.core;

import com.furiusmax.prismengine.core.PrismDefinition.*;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Changes applied to one cast of an effect, so abilities can reuse a file with another color or size
 *
 * @param tint color replacing the hues of the effect as {@code 0xRRGGBB}, {@code -1} to keep them
 * @param scale size multiplier, from {@code 0.1} to {@code 8}
 * @param hand hand a hand effect comes out of whatever its file says, {@code null} to follow the file
 */
public record PrismCast(int tint, float scale, Side hand) {
    public static final PrismCast NONE = new PrismCast(-1, 1);

    public PrismCast {
        tint = tint < 0 ? -1 : tint & 0xFFFFFF;
        scale = Float.isFinite(scale) ? Math.max(0.1f, Math.min(8, scale)) : 1;
    }

    public PrismCast(int tint, float scale) {
        this(tint, scale, null);
    }

    /** @return this cast coming out of the given hand, {@code MAIN} being the weapon hand of the caster */
    public PrismCast onHand(Side side) {
        return new PrismCast(tint, scale, side);
    }

    /** @return the hand as a number, for the network and the saved world */
    public int handCode() {
        return hand == null ? 0 : hand.ordinal() + 1;
    }

    /** @return the cast described by those numbers */
    public static PrismCast of(int tint, float scale, int handCode) {
        Side[] sides = Side.values();
        return new PrismCast(tint, scale, handCode > 0 && handCode <= sides.length ? sides[handCode - 1] : null);
    }

    /** @return a cast with another color, keeping the size */
    public static PrismCast tinted(int rgb) {
        return new PrismCast(rgb, 1);
    }

    /** @return a cast with another size, keeping the colors */
    public static PrismCast scaled(float scale) {
        return new PrismCast(-1, scale);
    }

    /**
     * @param text color as {@code RRGGBB}, with or without {@code #}
     * @return the color as an integer
     * @throws IllegalArgumentException if it is not a color
     */
    public static int parseColor(String text) {
        String hex = text.startsWith("#") ? text.substring(1) : text;
        if (!hex.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Use a color like 40A0FF");
        return Integer.parseInt(hex, 16);
    }

    /**
     * Recolors keeping the brightness and the whiteness of the original, so a white hot core stays
     * bright and grey smoke stays grey
     *
     * @param argb original color
     * @param tint new hue as {@code 0xRRGGBB}
     * @return the recolored value, with the original alpha
     */
    public static int recolor(int argb, int tint) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float value = max / 255f, white = max == 0 ? 0 : (float) min / max;
        int out = argb & 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int channel = tint >> shift & 255;
            out |= Math.round((channel + (255 - channel) * white) * value) << shift;
        }
        return out;
    }

    /**
     * @param definition effect as written in its file
     * @return the effect with this cast applied, the same instance if nothing changes
     */
    public PrismDefinition apply(PrismDefinition definition) {
        if (tint < 0 && scale == 1 && (hand == null || hand == definition.anchor().side())) return definition;
        Anchor a = definition.anchor();
        Anchor anchor = new Anchor(a.type(), hand != null ? hand : a.side(), scale(a.offset()), scale(a.motion()),
                a.firstPersonOffset(), a.firstPersonScale(), a.lock());
        List<Layer> layers = new ArrayList<>();
        for (Layer l : definition.layers()) layers.add(apply(l));
        Hit hit = definition.hit();
        if (hit != null) {
            hit = new Hit(hit.prism(), hit.shader(), hit.range() * scale, hit.angle(), hit.speed() * scale, hit.time());
        }
        React react = definition.react();
        if (react != null) {
            react = new React(react.at(), react.range() * scale, react.angle(), react.speed() * scale, react.max(),
                    react.rules());
        }
        return new PrismDefinition(definition.duration(), definition.loop(), anchor, List.copyOf(layers),
                definition.bind(), hit, react);
    }

    private Layer apply(Layer l) {
        int[] colors = l.colors().clone();
        if (tint >= 0) for (int i = 0; i < colors.length; i++) colors[i] = recolor(colors[i], tint);
        Map<Channel, Curve> curves = new EnumMap<>(Channel.class);
        l.curves().forEach((channel, curve) -> curves.put(channel,
                channel.neutral() != 0 ? curve : new Curve(curve.times(), scale(curve.values()), curve.eases())));
        Extra e = l.extra();
        Extra extra = new Extra(scale(e.width()), scale(e.to()), e.aim(), e.length() * scale, e.segments(),
                e.jitter() * scale, e.flicker(), e.strands(), e.shape(), scale(e.radius()), e.height() * scale,
                e.spin(), e.scroll(), e.tile(), e.grid(), e.facing());
        Fx f = l.fx();
        Fx fx = new Fx(f.sound(), f.volume(), f.pitch(), f.range() * scale,
                l.type() == PrismDefinition.Type.FORCE ? f.strength() * scale : f.strength(), f.frequency(), f.intensity(), f.follow(), f.warp(), f.pitchRandom(),
                f.angle(), f.speed() * scale, f.lift() * scale,
                f.hold(), f.recover());
        Body b = l.body();
        Body body = new Body(b.fromBody(), b.turbulence() * scale, b.turbulenceScale() * scale, b.attract() * scale,
                b.interval(), b.minSpeed(), b.rim(), b.base(), b.tip(), b.swing(), b.fromBurn(),
                b.lifeMin(), b.sizeRandom(), tinted(b.colorRandom()), b.pushable(), b.shape());
        Fog g = l.fog();
        Fog fog = new Fog(g.volume(), g.density(), g.softness(), g.noise(), g.noiseScale() * scale, scale(g.drift()),
                g.emission(), g.fade());
        return new Layer(l.material(), l.shader(), l.space(), l.rate(), l.burst(), l.life(), scale(l.position()),
                l.spread() * scale, scale(l.velocity()), l.velocityRandom() * scale, scale(l.acceleration()),
                scale(l.size()), colors, l.at(), l.clips(), l.bursts(), curves, l.ring() * scale,
                l.radial() * scale, l.orbit(), l.type(), l.glow(), l.glowRadius(), extra, l.orient(), l.drag(),
                l.ground(), fx, l.physics(), l.art(), body, fog, l.impact(), l.grand());
    }

    private int[] tinted(int[] colors) {
        if (colors == null || tint < 0) return colors;
        int[] out = colors.clone();
        for (int i = 0; i < out.length; i++) out[i] = recolor(out[i], tint);
        return out;
    }

    private float[] scale(float[] values) {
        float[] out = values.clone();
        for (int i = 0; i < out.length; i++) out[i] *= scale;
        return out;
    }
}
