package org.kylebeep.legacyconnector.core;

/**
 * What an entity knows of the water of 1.7.10 mods ({@code v1_7_10.bridge.MaterialWater1710}): such a block holds no fluid of the game. The game's own
 * question ({@code isInWater}) answers yes in it; where that would also move the entity the game's way, on top of the old one, this is asked.
 */
public interface ModsWater {
    /** In a mod's water and in none of the game's. */
    boolean legacyconnector$onlyModsWater();

    /** The eyes are in a mod's water. */
    boolean legacyconnector$eyesInModsWater();

    static boolean only(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$onlyModsWater();
    }

    static boolean eyes(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$eyesInModsWater();
    }
}
