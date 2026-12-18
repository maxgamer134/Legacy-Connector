package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * A Forge 1.20.1 mod that declares itself client-only: every mod of the jar depends on {@code minecraft} with {@code side="CLIENT"}. Forge had no way to
 * keep such a mod from being constructed on a dedicated server, so its {@code @Mod} class (which often names client classes such as {@code Screen})
 * failed there with "invalid dist DEDICATED_SERVER". NeoForge has the declaration a 1.21.1 build of the mod would use: {@code @Mod(dist = CLIENT)} and
 * {@code @EventBusSubscriber(value = CLIENT)}. The jar gets those, so a server keeps the mod listed but never loads its client code; a client is unchanged.
 * Annotations that already name sides are left as the mod wrote them.
 */
final class ClientOnlyMods1201 {
    private static final String MOD = "Lnet/neoforged/fml/common/Mod;";
    private static final String SUBSCRIBER = "Lnet/neoforged/fml/common/EventBusSubscriber;";
    private static final String DIST = "Lnet/neoforged/api/distmarker/Dist;";

    private static final Pattern TABLE = Pattern.compile("(?m)^\\s*\\[\\[?([^\\]]+)\\]\\]?\\s*(?:#.*)?$");
    private static final Pattern MOD_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern SIDE = Pattern.compile("(?m)^\\s*side\\s*=\\s*[\"']([^\"']+)[\"']");

    private ClientOnlyMods1201() {}

    /**
     * @param toml the jar's Forge {@code mods.toml}
     * @return true when the file declares at least one mod and every declared mod depends on {@code minecraft} on the client side only
     */
    static boolean clientOnly(String toml) {
        if (toml == null) return false;
        Set<String> mods = new LinkedHashSet<>();
        Map<String, String> minecraftSide = new HashMap<>();
        Matcher t = TABLE.matcher(toml);
        List<int[]> spans = new ArrayList<>();
        List<String> names = new ArrayList<>();
        while (t.find()) {
            spans.add(new int[] {t.start(), t.end()});
            names.add(t.group(1).strip());
        }
        for (int i = 0; i < spans.size(); i++) {
            String body = toml.substring(spans.get(i)[1], i + 1 < spans.size() ? spans.get(i + 1)[0] : toml.length());
            String name = names.get(i);
            Matcher id = MOD_ID.matcher(body);
            if (name.equals("mods")) {
                if (id.find()) mods.add(id.group(1));
            } else if (name.startsWith("dependencies.")) {
                if (!id.find() || !id.group(1).equals("minecraft")) continue;
                Matcher side = SIDE.matcher(body);
                minecraftSide.put(name.substring("dependencies.".length()).strip(), side.find() ? side.group(1).toUpperCase(java.util.Locale.ROOT) : "BOTH");
            }
        }
        if (mods.isEmpty()) return false;
        for (String mod : mods) {
            if (!"CLIENT".equals(minecraftSide.get(mod))) return false;
        }
        return true;
    }

    /**
     * Whether the jar ships data-pack content ({@code data/<namespace>/...} JSON: recipes, loot tables, tags, world generation): server content, so the
     * jar is not a client-only mod whatever its dependency sides say. Forge 1.20.1 never kept a mod off a server because of a dependency's side (the
     * side only says where that dependency is checked), and mods with blocks and recipes declare {@code side="CLIENT"} on {@code minecraft} by mistake
     * (Supplementaries 1.20.1): limiting those to the client left a dedicated server without any of their content, silently.
     */
    static boolean shipsServerData(java.util.Collection<String> entries) {
        for (String e : entries) {
            if (e.startsWith("data/") && e.endsWith(".json") && e.indexOf('/', "data/".length()) > 0) return true;
        }
        return false;
    }

    /** @return the number of annotations that were limited to the client */
    static int apply(List<ClassNode> nodes) {
        int changed = 0;
        for (ClassNode n : nodes) {
            if (n.visibleAnnotations == null) continue;
            for (AnnotationNode a : n.visibleAnnotations) {
                if (a.desc.equals(MOD) && !has(a, "dist")) {
                    put(a, "dist");
                    changed++;
                } else if (a.desc.equals(SUBSCRIBER) && !has(a, "value")) {
                    put(a, "value");
                    changed++;
                }
            }
        }
        return changed;
    }

    private static boolean has(AnnotationNode a, String key) {
        if (a.values == null) return false;
        for (int i = 0; i < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return true;
        return false;
    }

    private static void put(AnnotationNode a, String key) {
        if (a.values == null) a.values = new ArrayList<>();
        List<Object> sides = new ArrayList<>();
        sides.add(new String[] {DIST, "CLIENT"});
        a.values.add(key);
        a.values.add(sides);
    }
}
