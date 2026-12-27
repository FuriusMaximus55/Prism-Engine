package com.furiusmax.prismengine.core;

import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What one copy of an effect costs to draw at its busiest, worked out from its file alone. The score is a rough
 * guide to compare effects and find the expensive part, not a measurement.
 *
 * @param particles most sprites alive at once
 * @param draws draw calls, one per material
 * @param glowPasses blur chains of the glow, one per radius in use
 * @param fill square blocks covered by all sprites together, what overdraw grows with
 * @param fog fog volumes, the most expensive kind of layer
 * @param screen distortion and scan layers, each reading the whole picture
 * @param lights dynamic lights
 * @param reactions most effects the surroundings may add
 * @param score all of it in one number
 * @param level how heavy that is
 * @param tips what to change first, empty when nothing stands out
 */
public record CostEstimate(int particles, int draws, int glowPasses, int fill, int fog, int screen, int lights,
                           int reactions, int score, Level level, List<String> tips) {

    public enum Level { LIGHT, MEDIUM, HEAVY }

    /**
     * @param definition effect to look at
     * @return its estimated cost
     */
    public static CostEstimate of(PrismDefinition definition) {
        double particles = 0, fill = 0;
        int fog = 0, screen = 0, lights = 0;
        Set<String> materials = new HashSet<>();
        Set<PrismDefinition.GlowRadius> glows = new HashSet<>();
        for (Layer layer : definition.layers()) {
            Type type = layer.type();
            if (type == Type.FOG) fog++;
            else if (type == Type.DISTORT || type == Type.SCAN) screen++;
            else if (type == Type.LIGHT) lights++;
            if (!type.drawn()) continue;
            if (type == Type.CREATURE) particles += layer.grand().count() * 1.5;
            materials.add((layer.shader() != null ? "@" + layer.shader() : layer.material()) + '|' + layer.glow()
                    + '|' + (layer.glow() > 0 ? layer.glowRadius() : null) + '|' + layer.art().solid()
                    + '|' + layer.art().model());
            if (layer.glow() > 0) glows.add(layer.glowRadius());
            if (type == Type.SPRITES) {
                double alive = alive(layer, definition.duration());
                particles += alive;
                // Sprites shrink or grow over their life, their middle size stands for all of it
                double size = (layer.size()[0] + layer.size()[1]) / 2;
                fill += alive * size * size;
            }
        }
        int reactions = definition.react() == null ? 0 : definition.react().max();
        double score = particles / 40 + materials.size() * 1.5 + glows.size() * 4 + fill / 8 + fog * 35 + screen * 5
                + lights * 3 + reactions * 0.5;
        List<String> tips = new ArrayList<>();
        if (fog > 1) tips.add("More than one fog volume is expensive");
        if (particles > 1200) tips.add("Many particles: lower rate or life");
        if (fill > 150) tips.add("Big overlapping sprites: make them smaller or fewer");
        if (glows.size() > 2) tips.add("Every glow radius adds a blur: use one or two");
        if (materials.size() > 10) tips.add("Many materials: layers that share one draw together");
        if (lights > 2) tips.add("Only the nearest lights show, one or two are enough");
        if (screen > 2) tips.add("Several distortions cost as much as each one");
        return new CostEstimate((int) Math.round(particles), materials.size(), glows.size(),
                (int) Math.round(fill), fog, screen, lights, reactions, (int) Math.round(score),
                score < 32 ? Level.LIGHT : score < 80 ? Level.MEDIUM : Level.HEAVY, List.copyOf(tips));
    }

    /** Sprites alive at once: the steady flow over one lifetime plus the bursts that can overlap */
    private static double alive(Layer layer, float duration) {
        float life = layer.life();
        double steady = layer.rate() * Math.min(life, duration);
        double bursts = layer.burst();
        float[][] marks = layer.bursts();
        double most = 0;
        for (float[] first : marks) {
            double together = 0;
            for (float[] other : marks) {
                if (other[0] >= first[0] && other[0] < first[0] + life) together += other[1];
            }
            most = Math.max(most, together);
        }
        return steady + bursts + most;
    }
}
