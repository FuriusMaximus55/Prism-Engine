package com.furiusmax.prismengine.client;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/** Entities a shatter layer stands in for are not drawn while it plays */
public final class HiddenEntities {
    private static final Map<Integer, Long> HIDDEN = new HashMap<>();

    private HiddenEntities() {
    }

    /** Hides an entity for a moment, called every tick */
    static void hide(int id) {
        HIDDEN.put(id, System.currentTimeMillis() + 120);
    }

    public static void render(RenderLivingEvent.Pre<?, ?> event) {
        if (HIDDEN.isEmpty()) return;
        Long until = HIDDEN.get(event.getEntity().getId());
        if (until == null) return;
        if (until < System.currentTimeMillis()) HIDDEN.remove(event.getEntity().getId());
        else event.setCanceled(true);
    }
}
