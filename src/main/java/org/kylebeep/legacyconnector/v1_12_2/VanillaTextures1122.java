package org.kylebeep.legacyconnector.v1_12_2;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Vanilla textures named the 1.12 way ("blocks/dirt", "minecraft:blocks/slime") as 1.21.1 names them. The loader's resource converter does
 * this for the model files of a mod's jar (VanillaTextureRenames, which this mirrors and whose table file it reads: build.gradle copies
 * legacyconnector/resource/vanilla-texture-renames.tsv from the loader); blockstate texture overrides turned into generated models at runtime
 * (Tinkers' Construct's slime dirt: "particle": "blocks/dirt") need the same rename.
 */
public final class VanillaTextures1122 {
    private VanillaTextures1122() {}

    /** "block/old" or "item/old" to the new basename path. */
    private static final Map<String, String> RENAMES = new HashMap<>();
    /** The other way round; of two old names of one picture the first in the table. */
    private static final Map<String, String> OLD_NAMES = new HashMap<>();

    static {
        try (InputStream in = VanillaTextures1122.class.getResourceAsStream("/legacyconnector/resource/vanilla-texture-renames.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isEmpty() || line.charAt(0) == '#') continue;
                    String[] f = line.split("\t");
                    if (f.length >= 3 && (f[0].equals("block") || f[0].equals("item"))) {
                        RENAMES.put(f[0] + "/" + f[1], f[0] + "/" + f[2]);
                        OLD_NAMES.putIfAbsent(f[0] + "/" + f[2], f[0] + "/" + f[1]);
                    }
                }
            }
        } catch (IOException ignored) {
            // a missing table only leaves the folder move
        }
    }

    /** The 1.21.1 path of a vanilla texture path ({@code blocks/dirt} gives {@code block/dirt}). */
    public static String modern(String path) {
        if (path.startsWith("blocks/")) path = "block/" + path.substring("blocks/".length());
        else if (path.startsWith("items/")) path = "item/" + path.substring("items/".length());
        String renamed = RENAMES.get(path);
        return renamed != null ? renamed : path;
    }

    /**
     * The sprite of today for one of the game's own in 1.12.2 ({@code blocks/x}, {@code items/x}; without a folder a block's). What 1.7.10 had already goes
     * its way (its water and map are pictures of the layer, a mod may ship one in the game's folder); the names that came after it
     * (the stones, concrete, glazed terracotta, the other doors) are only in this table.
     */
    public static String sprite(String path) {
        boolean item = path.startsWith("items/");
        String full = org.kylebeep.legacyconnector.core.Ids.normalizePath(item || path.startsWith("blocks/") ? path : "blocks/" + path);
        String known = org.kylebeep.legacyconnector.v1_7_10.Assets1710.texture(path, !item);
        String moved = "minecraft:" + (item ? "item/" : "block/") + full.substring(full.indexOf('/') + 1);
        return known.equals(moved) ? "minecraft:" + modern(full) : known;
    }

    /** The 1.12.2 path of a 1.21.1 texture path ({@code block/oak_planks} gives {@code blocks/planks_oak}). */
    public static String legacy(String path) {
        path = OLD_NAMES.getOrDefault(path, path);
        if (path.startsWith("block/")) return "blocks/" + path.substring("block/".length());
        if (path.startsWith("item/")) return "items/" + path.substring("item/".length());
        return path;
    }
}
