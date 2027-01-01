package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/**
 * The armor sets of a jar that brings its own copy of the game's player renderer. Before Forge (and in mods that did not use it) an armor set was one more
 * name in that class's list, and the set's items were made with its place in the list as a plain number. The copy is dropped like every edit of a game
 * class, so its list is kept as a file of the jar ({@link BetaDeobfuscator#ARMOR_NAMES}) and the runtime looks the number up there (#786).
 * Beta 1.7.3 does the same in its own name step.
 */
final class OwnArmorNames {
    private OwnArmorNames() {}

    /** Call before the name step, which drops the copy. {@code resources} takes the list; returns the report note, or null when the jar has none. */
    static String keep(LegacyVersion version, Map<String, byte[]> classes, Map<String, byte[]> resources) {
        if (version == null || !version.flatNames() && version != LegacyVersion.V1_5_2) return null;
        List<String> found = List.of();
        for (var e : classes.entrySet()) {
            // the renderer has no package here (obfuscated); its list is told by the game's five names at the start, whatever letters the class has
            if (e.getKey().indexOf('/') >= 0 || !names(e.getValue(), "cloth") || !names(e.getValue(), "chain")) continue;
            List<String> list = BetaDeobfuscator.armorNames(e.getValue());
            if (list.size() > Math.max(GAME, found.size())) found = list;
        }
        if (found.isEmpty()) return null;
        resources.put(BetaDeobfuscator.ARMOR_NAMES, String.join("\n", found).getBytes(StandardCharsets.UTF_8));
        return "Armor textures of the jar's own player renderer: " + found.subList(GAME, found.size());
    }

    private static final int GAME = 5;

    /** True when the class file has the string as a constant (its length and bytes), without reading the class. */
    private static boolean names(byte[] cls, String text) {
        byte[] t = text.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 2; i + t.length <= cls.length; i++) {
            if (cls[i - 1] != t.length || cls[i - 2] != 0) continue;
            for (int k = 0; k < t.length; k++) if (cls[i + k] != t[k]) continue outer;
            return true;
        }
        return false;
    }
}
