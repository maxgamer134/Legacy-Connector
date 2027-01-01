package org.kylebeep.legacyconnector.compat.jdk;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Names of the game's classes as keys of saved data ({@code tag.setTag(c.getName(), ...)}). Until 1.7.10 and 1.12.2 mods were told the original names
 * ({@link LegacyClassNames}), such an entry was saved under the relocated name. A mod that asks for the original one is given that entry, sees it under the
 * original name, and its next write under that name takes the place of the old entry. Where both are there, the original name's is the newer one and counts.
 * {@code roots} are the packages the asking version's classes are under ({@link LegacyPrefixes}).
 */
public final class SavedNameKeys {
    private static final java.util.regex.Pattern GAME = java.util.regex.Pattern.compile("(?=net\\.minecraft|cpw\\.mods\\.fml)");

    private SavedNameKeys() {}

    /** Whether a key can hold such a name at all: false at once for nearly every key. */
    private static boolean original(String key) {
        return key != null && key.length() > 13 && (key.contains("net.minecraft") || key.contains("cpw.mods.fml"));
    }

    private static boolean relocated(String key) {
        return key.length() > 30 && key.contains("legacyconnector");
    }

    private static String under(String key, String root) {
        return GAME.matcher(key).replaceAll(root);
    }

    /** The key the entry {@code key} is under: itself, or the relocated name when only that is there. */
    public static String stored(CompoundTag tag, String key, String[] roots) {
        if (!original(key) || tag.contains(key)) return key;
        for (String root : roots) {
            String old = under(key, root);
            if (tag.contains(old)) return LegacyClassNames.mayMeanOld() ? old : key;
        }
        return key;
    }

    /** After {@code key} was written or removed: the entry an earlier build kept under the relocated name goes too. */
    public static void replaced(CompoundTag tag, String key, String[] roots) {
        if (!original(key)) return;
        for (String root : roots) {
            String old = under(key, root);
            if (!tag.contains(old)) continue;
            if (!LegacyClassNames.mayMeanOld()) return;
            tag.remove(old);
        }
    }

    /** The keys as the calling mod knows them, or null when they are those of the tag. */
    public static Set<String> names(CompoundTag tag, String[] roots) {
        boolean any = false;
        for (String key : tag.getAllKeys()) if (any = relocated(key)) break;
        if (!any || !LegacyClassNames.toldOriginals()) return null;
        Set<String> out = new LinkedHashSet<>();
        for (String key : tag.getAllKeys()) out.add(name(tag, key, roots));
        return out;
    }

    private static String name(CompoundTag tag, String key, String[] roots) {
        if (!relocated(key)) return key;
        String name = LegacyClassNames.withoutRoots(key);
        if (tag.contains(name)) return name;
        for (String root : roots) if (tag.contains(under(name, root))) return name;
        return key; // another version's: it could not be asked for by that name
    }

    /** The same for a table by name read from a save: moves the entry of the relocated name to {@code key} when that has none. */
    public static <V> void adopt(Map<String, V> table, String key, String[] roots) {
        if (!original(key) || table.containsKey(key)) return;
        for (String root : roots) {
            String old = under(key, root);
            if (!table.containsKey(old)) continue;
            if (LegacyClassNames.mayMeanOld()) table.put(key, table.remove(old));
            return;
        }
    }

    /** The relocated forms of a name of saved data; none for a name without a class of the game. */
    public static java.util.List<String> older(String name, String[] roots) {
        if (!original(name) || !LegacyClassNames.mayMeanOld()) return java.util.List.of();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String root : roots) out.add(under(name, root));
        return out;
    }

    /** Whether two tags that differ are the same but for relocated names, for a mod that sees them alike. */
    public static boolean alike(Tag a, Tag b) {
        Tag plainA = plain(a), plainB = plain(b);
        return (plainA != a || plainB != b) && plainA.equals(plainB) && LegacyClassNames.toldOriginals();
    }

    /** The tag with the original names as keys and texts; the tag itself when it has no relocated ones. */
    public static Tag plain(Tag tag) {
        if (tag instanceof StringTag s) {
            String text = s.getAsString(), name = LegacyClassNames.original(text);
            return name == text ? tag : StringTag.valueOf(name);
        }
        if (tag instanceof CompoundTag c) {
            CompoundTag out = null;
            for (String key : c.getAllKeys()) {
                Tag value = c.get(key), plain = plain(value);
                String name = relocated(key) ? LegacyClassNames.withoutRoots(key) : key;
                if (plain == value && name.equals(key)) continue;
                if (out == null) {
                    out = new CompoundTag();
                    for (String k : c.getAllKeys()) out.put(k, c.get(k));
                }
                if (!name.equals(key)) {
                    out.remove(key);
                    if (c.contains(name)) continue; // the newer one counts
                }
                out.put(name, plain);
            }
            return out == null ? tag : out;
        }
        if (tag instanceof ListTag l && (l.getElementType() == Tag.TAG_STRING || l.getElementType() == Tag.TAG_LIST || l.getElementType() == Tag.TAG_COMPOUND)) {
            ListTag out = null;
            for (int i = 0; i < l.size(); i++) {
                Tag value = l.get(i), plain = plain(value);
                if (plain == value) continue;
                if (out == null) {
                    out = new ListTag();
                    out.addAll(l);
                }
                out.set(i, plain);
            }
            return out == null ? tag : out;
        }
        return tag;
    }
}
