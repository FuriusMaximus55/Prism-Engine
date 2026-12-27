package com.furiusmax.prismengine.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;

/** How lit a spot looks right now, for what has no light of its own */
final class SceneLight {
    private SceneLight() {}

    /**
     * @param level world being drawn
     * @param pos block to look at
     * @param partial progress between two ticks
     * @return brightness from about {@code 0.05}, in the dark, to {@code 1}
     */
    static float at(ClientLevel level, BlockPos pos, float partial) {
        // A point just inside the ground has no light of its own and would come out black
        if (level.getBlockState(pos).isSolidRender(level, pos)) pos = pos.above();
        // The stored sky light is the same day and night, the time of day and the weather have to be applied to it
        float day = Math.max(0, Math.min(1, (level.getSkyDarken(partial) - 0.2f) / 0.8f));
        float sky = level.getBrightness(LightLayer.SKY, pos) / 15f * (0.2f + 0.8f * day);
        float block = level.getBrightness(LightLayer.BLOCK, pos) / 15f * 0.9f;
        return 0.05f + 0.95f * Math.max(sky, block);
    }
}
