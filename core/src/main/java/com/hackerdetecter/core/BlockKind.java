package com.hackerdetecter.core;

/**
 * Coarse classification of a block, as far as movement checks care.
 * Each platform adapter maps its own block states onto these.
 */
public enum BlockKind {
    /** No collision (air, grass, flowers, signs, ...). */
    AIR(false),
    /** Anything with a collision shape a player can stand on. */
    SOLID(true),
    /** Ice of any kind: solid, but allows very high horizontal speeds. */
    ICE(true),
    /** Slime blocks, beds: solid, but can launch players upwards. */
    BOUNCY(true),
    /** Soul sand, honey, mud: solid, slows players, can stick them to walls. */
    STICKY(true),
    /** Water, lava, bubble columns. */
    LIQUID(false),
    /** Ladders, vines, scaffolding, twisting/weeping vines. */
    CLIMBABLE(false),
    /** Cobweb, sweet berry bush, powder snow. */
    WEB(false);

    private final boolean support;

    BlockKind(boolean support) {
        this.support = support;
    }

    /** True if a player can stand on top of this block. */
    public boolean isSupport() {
        return support;
    }
}
