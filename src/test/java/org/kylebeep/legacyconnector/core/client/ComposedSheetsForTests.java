package org.kylebeep.legacyconnector.core.client;

/** The vanilla-named pictures the layer composes itself, for tests that ask whether an old path leads to a picture. */
public final class ComposedSheetsForTests {
    private ComposedSheetsForTests() {}

    /** Whether the pack or the texture lookups make {@code path} ({@code textures/....png}) from the game's sprites. */
    public static boolean composes(String path) {
        if (!path.startsWith("textures/") || !path.endsWith(".png")) return false;
        String name = path.substring("textures/".length(), path.length() - ".png".length());
        if (LegacySplitSheets.sheets().containsKey(name)) return true;
        if (LegacyChestSheets.DOUBLES.stream().anyMatch(n -> name.equals("entity/chest/" + n + "_double"))) return true;
        if (LegacyChestSheets.SINGLES.stream().anyMatch(n -> name.equals(LegacyChestSheets.SINGLE + n))) return true;
        // whatever else LegacySplitSheets really puts into the generated pack (the old glint picture)
        var made = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        LegacySplitSheets.contribute(made);
        if (made.containsKey(LegacySplitSheets.file(name))) return true;
        // made on demand by the lookups (LegacyCreativeTabs, LegacyParticleSheets, MapIcons1122, LegacyMapIconSheet)
        return java.util.Set.of("gui/container/creative_inventory/tabs", "entity/explosion", "particle/footprint", "particle/particles",
                "map/legacy/map_icons_4x4", "map/legacy/map_icons_1710",
                // composed into the generated pack by LegacyGuiTextures
                "gui/legacy_villager").contains(name);
    }
}
