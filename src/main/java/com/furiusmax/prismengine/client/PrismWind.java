package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.Gust;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Space;
import java.util.ArrayList;
import java.util.List;

/** The gusts blowing right now. Effects ask them where to show what they draw, their simulation never changes */
final class PrismWind {
    static final int LIMIT = 4;

    /** A gust and the effect that blew it, which is never affected by it */
    static final class Blow {
        final Gust gust;
        final PrismInstance source;
        int ticks;

        private Blow(Gust gust, PrismInstance source) {
            this.gust = gust;
            this.source = source;
        }

        /** @return seconds since the gust started, for the frame being drawn */
        float age(float partial) {
            return (ticks + partial) / 20f;
        }

        /** @return whether it parts what a layer of an effect holds */
        boolean reaches(PrismInstance instance, Layer layer) {
            if (source == instance || instance.preview()) return false;
            // The hand effects of the caster stay on the hand
            return layer.space() == Space.WORLD || instance.entity() == null || source.entity() != instance.entity();
        }
    }

    static final List<Blow> BLOWING = new ArrayList<>();

    private PrismWind() {}

    static void blow(Gust gust, PrismInstance source) {
        if (BLOWING.size() >= LIMIT) BLOWING.remove(0);
        BLOWING.add(new Blow(gust, source));
    }

    /** Called once per tick, before the effects move */
    static void tick() {
        BLOWING.removeIf(blow -> blow.ticks / 20f > blow.gust.duration());
        for (Blow blow : BLOWING) blow.ticks++;
    }

    static void clear() {
        BLOWING.clear();
    }

    /**
     * @param x world position of something a layer draws
     * @param seed from 0 to 1, spreads apart what sits on the axis of a gust
     * @param out receives the displacement to draw it with
     * @return how open the way is there, from 0 to 1
     */
    static double part(PrismInstance instance, Layer layer, double x, double y, double z, float seed, float partial,
                       float[] out) {
        out[0] = out[1] = out[2] = 0;
        double open = 0;
        for (int i = 0; i < BLOWING.size(); i++) {
            Blow blow = BLOWING.get(i);
            if (blow.reaches(instance, layer)) {
                open = Math.max(open, blow.gust.part(x, y, z, blow.age(partial), seed, out));
            }
        }
        return open;
    }
}
