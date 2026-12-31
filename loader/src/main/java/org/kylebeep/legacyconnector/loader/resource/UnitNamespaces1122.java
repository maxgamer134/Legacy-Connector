package org.kylebeep.legacyconnector.loader.resource;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LoaderFlags;

/**
 * The files of a 1.12.2 mod that runs next to a newer hosted copy of itself ({@link LegacyModDecl#namespaceOverride}). Its blocks and items are registered
 * under the unit id ({@code bloodmagic_l1122}), and the game looks for a block's files under the block's namespace: so the asset and data folders named
 * after the mod move there, in its own jar and in the jars of the other 1.12.2 mods (add-ons that bring files for it), and the names in the files the
 * game itself reads follow. Files only the mods' code reads keep their text: the runtime (UnitIds1122) changes the namespace where they ask for a name.
 */
public final class UnitNamespaces1122 {
    private static final Pattern FOLDER = Pattern.compile("((?:legacyconnector_legacy/|legacyconnector_raw/|legacyconnector_written/)?(?:assets|data)/)([^/]+)(/.*)");
    /** What the game reads, by its place in the pack: names in it are ids of the modern game. */
    private static final Pattern GAME_JSON = Pattern.compile("assets/[^/]+/(?:(?:blockstates|models|shaders|atlases|particles|font)/.+\\.(?:json|mcmeta)|sounds\\.json|textures/.+\\.mcmeta)|data/.+\\.json");
    private static final Pattern GAME_TEXT = Pattern.compile("assets/[^/]+/(?:models/.+\\.(?:obj|mtl)|optifine/.+\\.properties)");

    private UnitNamespaces1122() {}

    /** The 1.12.2 mods among the jars with a namespace of their own, as {@code mod id=unit id} pairs for the runtime; empty without one. */
    public static String describe(List<LegacyJar> jars) {
        Map<String, String> pairs = new TreeMap<>();
        for (LegacyJar jar : jars) {
            if (jar.version != LegacyVersion.V1_12_2) continue;
            for (LegacyModDecl m : jar.mods) if (m.namespaceOverride != null) pairs.put(m.modernId(), m.namespaceOverride);
        }
        return String.join(",", pairs.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
    }

    /** The pairs of {@link #describe} the runtime was told. */
    public static Map<String, String> current() {
        Map<String, String> pairs = new LinkedHashMap<>();
        for (String pair : LoaderFlags.UNIT_NAMESPACES_1122.get("").split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) pairs.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return pairs;
    }

    /** Moves the folders and changes the names in a translated 1.12.2 jar's files; the number of files moved. */
    public static int apply(Map<String, byte[]> resources, Map<String, String> pairs) {
        if (pairs.isEmpty()) return 0;
        Pattern quoted = Pattern.compile("(\"#?)(" + alternatives(pairs) + ")(?=:)", Pattern.CASE_INSENSITIVE);
        Pattern bare = Pattern.compile("(?<![A-Za-z0-9_.:-])()(" + alternatives(pairs) + ")(?=:)", Pattern.CASE_INSENSITIVE);
        Map<String, byte[]> out = new LinkedHashMap<>();
        int moved = 0;
        for (var e : resources.entrySet()) {
            String name = e.getKey();
            byte[] data = e.getValue();
            Matcher folder = FOLDER.matcher(name);
            String to = folder.matches() ? pairs.get(folder.group(2).toLowerCase(java.util.Locale.ROOT)) : null;
            if (to != null) {
                name = folder.group(1) + to + folder.group(3);
                moved++;
            }
            if (GAME_JSON.matcher(name).matches()) data = rename(data, quoted, pairs);
            else if (GAME_TEXT.matcher(name).matches()) data = rename(data, bare, pairs);
            out.put(name, data);
        }
        resources.clear();
        resources.putAll(out);
        return moved;
    }

    private static String alternatives(Map<String, String> pairs) {
        return String.join("|", pairs.keySet().stream().map(Pattern::quote).toList());
    }

    /** The text with the namespaces changed; the same array when it names none (the class-only cache then serves the user's own file). */
    private static byte[] rename(byte[] data, Pattern names, Map<String, String> pairs) {
        // byte for byte: an .obj or a comment in another encoding stays as it is
        String text = new String(data, StandardCharsets.ISO_8859_1);
        Matcher m = names.matcher(text);
        if (!m.find()) return data;
        StringBuilder sb = new StringBuilder(text.length() + 64);
        do m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + pairs.get(m.group(2).toLowerCase(java.util.Locale.ROOT)))); while (m.find());
        return m.appendTail(sb).toString().getBytes(StandardCharsets.ISO_8859_1);
    }
}
