package com.furiusmax.prismengine.api.physics;

/**
 * Keys a pilot holds. Each axis is -1, 0 or 1
 *
 * @param turn A is -1, D is 1
 * @param forward S is -1, W is 1
 * @param lift sprint is -1, jump is 1
 */
public record ControlInput(int turn, int forward, int lift) {}
