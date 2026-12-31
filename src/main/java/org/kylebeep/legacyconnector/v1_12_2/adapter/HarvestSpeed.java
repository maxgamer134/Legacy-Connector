package org.kylebeep.legacyconnector.v1_12_2.adapter;

/** The game divides a tool's speed by 30 when the player may harvest the block and by 100 when not, as 1.12 did. */
public final class HarvestSpeed {
    private HarvestSpeed() {}

    /** {@code progress}, made with the game's answer {@code used}, remade with the answer {@code wanted}. */
    public static float of(float progress, boolean wanted, boolean used) {
        if (wanted == used) return progress;
        return wanted ? progress * 100.0F / 30.0F : progress * 30.0F / 100.0F;
    }
}
