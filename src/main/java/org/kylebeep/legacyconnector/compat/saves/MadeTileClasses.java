package org.kylebeep.legacyconnector.compat.saves;

/**
 * WORLD COMPAT (ForgeMultipart, worlds saved with Legacy Connector up to 0.6.3). ForgeMultipart makes the classes of its tile entities while the game runs and
 * numbers them anew each time ({@code ASMMixinFactory.nextName}: the simple name of the base class, {@code _cmp$$}, a number). It tells the game to save all of
 * them as {@code savedMultipart}. Those builds did not listen and saved them under the name of the class, which no later start of the game has. The data
 * beside it are whole. Nothing is saved that way any more; this can go when such worlds are no longer of interest.
 */
public final class MadeTileClasses {
    private MadeTileClasses() {}

    /** The id the mod gave the tiles of this class, or null. */
    public static String idOf(String className) {
        return className.startsWith("TileMultipart") && className.contains("_cmp$$") ? "savedMultipart" : null;
    }
}
