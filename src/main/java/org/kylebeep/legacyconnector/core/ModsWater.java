package org.kylebeep.legacyconnector.core;

/**
 * What an entity knows of the water of 1.7.10 mods ({@code v1_7_10.bridge.MaterialWater1710}) and of the lava of 1.7.10 and 1.12.2 mods
 * ({@link MaterialLava}). The game's own questions ({@code isInWater}, {@code isInLava}) answer yes in it; where that would also move the entity the game's
 * way, on top of the old one, this is asked.
 */
public interface ModsWater {
    /** In a mod's water and in none of the game's. */
    boolean legacyconnector$onlyModsWater();

    /** In a mod's lava and in none of the game's. */
    boolean legacyconnector$onlyModsLava();

    /** In liquids of mods only, which carried no item. */
    boolean legacyconnector$fallsInLiquid();

    /** The eyes are in a mod's water. */
    boolean legacyconnector$eyesInModsWater();

    static boolean only(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$onlyModsWater();
    }

    static boolean onlyLava(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$onlyModsLava();
    }

    static boolean falls(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$fallsInLiquid();
    }

    static boolean eyes(Object entity) {
        return entity instanceof ModsWater w && w.legacyconnector$eyesInModsWater();
    }
}
