package org.kylebeep.legacyconnector.compat.backport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * The switches of mods that load with their copies of Minecraft 1.21.1 content switched off ({@code mods.disableBackportCopies};
 * {@code compat/backport/switches.tsv}). The mod reads its config file as always and the file keeps the player's value; only the answer to the mod is the
 * table's. The loader names the mods ({@link Flags#BACKPORT_COPIES}) and the switches that must stay on because content of the mod's own hangs on them there.
 * A switch the table does not know (a later version of the mod) is judged by its name: one named after something Minecraft 1.21.1 has is a copy.
 * No game class is touched here, a coremod asks early.
 */
public final class BackportSwitches {
    private static final String STANDS = "stands", OWN = "own", IF = " if ";

    /** One table row: {@code value} is what the mod is told, {@link #STANDS}, or {@link #OWN} (the file's value: a row whose condition is not met). */
    record Row(String mod, String file, String name, String value) {}

    /** The state for one value of {@link Flags#BACKPORT_COPIES}. */
    static final class Active {
        final String flag;
        /** mod id (lower case) to the switches the pack keeps on (lower case). */
        final Map<String, Set<String>> mods = new HashMap<>();
        /** "mod/switch" (lower case) the loader found content of the mod's own on: its copies stand for the game's. */
        final Set<String> standing = new HashSet<>();
        /** "mod/file/switch", lower case, to the row; without the kept ones. */
        final Map<String, Row> rows = new java.util.concurrent.ConcurrentHashMap<>();
        /** Switches of the table the player had turned off in the mod's file: what they add was never there. "mod/switch", lower case. */
        final Set<String> offBefore = java.util.concurrent.ConcurrentHashMap.newKeySet();

        Active(String flag) {
            this.flag = flag;
            for (String entry : flag.split(";")) {
                if (entry.isBlank()) continue;
                int colon = entry.indexOf(':');
                String mod = lower(colon < 0 ? entry : entry.substring(0, colon)).trim();
                Set<String> keep = new HashSet<>();
                for (String s : colon < 0 ? new String[0] : lower(entry.substring(colon + 1)).split(",")) {
                    if (s.startsWith("+")) standing.add(mod + "/" + s.substring(1));
                    else if (!s.isBlank()) keep.add(s);
                }
                mods.put(mod, keep);
            }
            if (mods.isEmpty()) return;
            for (Row r : table()) {
                Set<String> keep = mods.get(r.mod());
                if (keep == null || keep.contains(lower(r.name()))) continue;
                String value = r.value();
                int only = value.indexOf(IF);
                if (only >= 0) value = standing.contains(r.mod() + "/" + lower(value.substring(only + IF.length()))) ? value.substring(0, only) : OWN;
                else if (value.equals("false") && standing.contains(r.mod() + "/" + lower(r.name()))) value = STANDS;
                rows.put(r.mod() + "/" + lower(r.file()) + "/" + lower(r.name()), value.equals(r.value()) ? r : new Row(r.mod(), r.file(), r.name(), value));
            }
        }
    }

    private static volatile Active active;

    private BackportSwitches() {}

    static Active active() {
        String flag = Flags.BACKPORT_COPIES.get("");
        Active a = active;
        if (a == null || !a.flag.equals(flag)) {
            synchronized (BackportSwitches.class) {
                a = active;
                if (a == null || !a.flag.equals(flag)) active = a = new Active(flag);
            }
        }
        return a;
    }

    /** Whether any mod runs with its copies switched off. */
    public static boolean any() {
        return !active().mods.isEmpty();
    }

    static boolean any(String mod) {
        return active().mods.containsKey(lower(mod));
    }

    static List<Row> table() {
        List<Row> out = new ArrayList<>();
        for (String[] c : lines("switches.tsv", 4)) out.add(new Row(lower(c[0]), c[1], c[2], c[3]));
        return out;
    }

    /** The files whose switches each add a block, an item or a mob. */
    private static final Set<String> CONTENT = Set.of("blocksitems.cfg", "entities.cfg");
    private static volatile Set<String> names;

    /** The names of the blocks, items and entities of Minecraft 1.21.1. */
    static Set<String> names() {
        Set<String> n = names;
        if (n == null) {
            n = new HashSet<>();
            for (String[] c : lines("names.txt", 1)) n.add(c[0]);
            names = n;
        }
        return n;
    }

    /**
     * What Minecraft 1.21.1 has under the name of a switch ({@code enableGlowLichen}, {@code enableFoxes}, {@code enablePrecipice}: a music disc,
     * {@code enableCherryBlocks}: a kind of wood), or null. Only for the files of blocks, items and mobs: in the others a name says too little.
     */
    static String copied(String file, String name) {
        if (!CONTENT.contains(lower(file)) || !name.startsWith("enable") || name.length() == 6 || Character.isLowerCase(name.charAt(6))) return null;
        String what = lower(name.substring(6).replaceAll("(?<=[a-z0-9])(?=[A-Z])", "_"));
        List<String> tries = new ArrayList<>(List.of(what, "music_disc_" + what));
        if (what.endsWith("ies")) tries.add(what.substring(0, what.length() - 3) + "y");
        if (what.endsWith("es")) tries.add(what.substring(0, what.length() - 2));
        if (what.endsWith("s")) tries.add(what.substring(0, what.length() - 1));
        if (what.endsWith("_blocks")) {
            String kind = what.substring(0, what.length() - "_blocks".length());
            tries.addAll(List.of(kind, kind + "_planks", kind + "_block"));
        }
        for (String s : tries) if (names().contains(s)) return s;
        return null;
    }

    static List<String[]> lines(String name, int columns) {
        List<String[]> out = new ArrayList<>();
        try (java.io.InputStream in = BackportSwitches.class.getResourceAsStream("/legacyconnector/compat/backport/" + name)) {
            if (in == null) throw new IllegalStateException(name + " is missing");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] c = line.split("\t", -1);
                if (c.length != columns) throw new IllegalStateException(name + ": " + line);
                out.add(c);
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    private static Row row(java.io.File file, String name) {
        if (file == null || name == null) return null;
        Active a = active();
        if (a.rows.isEmpty() || file.getParentFile() == null) return null;
        return a.rows.get(lower(file.getParentFile().getName()) + "/" + lower(file.getName()) + "/" + lower(name));
    }

    /** The row for a switch no row names, by its name; null when it stays on. */
    private static Row unknown(java.io.File file, String name) {
        if (file == null || name == null || file.getParentFile() == null) return null;
        Active a = active();
        String mod = lower(file.getParentFile().getName());
        Set<String> keep = a.mods.get(mod);
        if (keep == null || keep.contains(lower(name))) return null;
        String of = copied(file.getName(), name);
        if (of == null) return null;
        Row r = new Row(mod, file.getName(), name, "false");
        if (a.rows.putIfAbsent(mod + "/" + lower(file.getName()) + "/" + lower(name), r) == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Backport").info("{}: {} is not in the list of its switches and named after minecraft:{}, so it is off"
                    + " (add it to mods.disableBackportCopies to keep it)", mod, name, of);
        }
        return r;
    }

    /** What a mod that asks for {@code name} of its config {@code file} is told; {@code value} is the file's. */
    public static boolean answer(java.io.File file, String name, boolean value) {
        Row r = row(file, name);
        if (r == null) r = unknown(file, name);
        if (r == null || r.value().equals(OWN)) return value;
        if (!value) active().offBefore.add(r.mod() + "/" + lower(r.name()));
        return r.value().equals(STANDS) ? value : Boolean.parseBoolean(r.value());
    }

    /** The numbers of the mod's enchantments, which its config file sets, and the game's enchantment of each. */
    private static final Map<String, String> ENCHANTMENTS = Map.of("frostwalkerid", "frost_walker", "mendingid", "mending", "swiftsneakid", "swift_sneak");
    private static final Map<Integer, String> NUMBERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The game's enchantment under the number a switched-off copy had, or null. */
    public static net.minecraft.resources.ResourceLocation enchantment(int number) {
        String path = NUMBERS.isEmpty() || !any() ? null : NUMBERS.get(number);
        return path == null ? null : net.minecraft.resources.ResourceLocation.withDefaultNamespace(path);
    }

    public static int answer(java.io.File file, String name, int value) {
        if (file != null && file.getParentFile() != null && lower(file.getName()).equals("enchantspotions.cfg") && any(file.getParentFile().getName())) {
            String path = ENCHANTMENTS.get(lower(name));
            if (path != null) NUMBERS.put(value, path);
        }
        Row r = row(file, name);
        return r == null ? value : Integer.parseInt(r.value());
    }

    /** The colour names by the mod's number (1 is white: the order of {@code BlockShulkerBox.colorIcons}); 0 is the box without a dye. */
    private static final List<String> BOX_COLOURS = List.of("", "white_", "orange_", "magenta_", "light_blue_", "yellow_", "lime_", "pink_", "gray_", "light_gray_", "cyan_",
            "purple_", "blue_", "brown_", "green_", "red_", "black_");

    /** The game's shulker box of the mod's colour number. */
    static String box(int colour) {
        return (colour < 0 || colour >= BOX_COLOURS.size() ? "" : BOX_COLOURS.get(colour)) + "shulker_box";
    }

    static int boxColour(String path) {
        return Math.max(0, BOX_COLOURS.indexOf(path.substring(0, path.length() - "shulker_box".length())));
    }

    /** The mod's list of what its boxes refuse names no shulker box, its own is refused by class: the game's boxes, which are its plain ones now, join it. */
    public static String[] answer(java.io.File file, String name, String[] value) {
        if (value == null || file == null || file.getParentFile() == null || !lower(name).equals("shulkerbans") || !lower(file.getName()).equals("functions.cfg")) return value;
        if (!lower(file.getParentFile().getName()).equals("etfuturum") || !replaced("etfuturum", "enableShulkerBoxes")) return value;
        List<String> out = new ArrayList<>(List.of(value));
        for (int i = 0; i < BOX_COLOURS.size(); i++) if (!out.contains("minecraft:" + box(i))) out.add("minecraft:" + box(i));
        return out.toArray(String[]::new);
    }

    /**
     * Whether what {@code switches} (all of them, comma separated; {@code a|b}: either of the two) add to {@code mod} is the game's now: none is kept on
     * by the pack.
     */
    static boolean replaced(String mod, String switches) {
        Set<String> keep = active().mods.get(lower(mod));
        if (keep == null) return false;
        if (!keep.isEmpty()) for (String s : lower(switches).split("[,|]")) if (keep.contains(s)) return false;
        return true;
    }

    /** Whether {@code name} was left on because content of the mod's own hangs on it, while its copies stand for the game's. */
    static boolean standing(String mod, String name) {
        return active().standing.contains(lower(mod) + "/" + lower(name));
    }

    /** Whether the player had one of {@code switches} (or each of its {@code a|b}) turned off in the mod's own file, so that the mod never had the content. */
    static boolean offBefore(String mod, String switches) {
        Set<String> off = active().offBefore;
        if (off.isEmpty()) return false;
        for (String needed : lower(switches).split(",")) {
            boolean on = false;
            for (String either : needed.split("\\|")) on |= !off.contains(lower(mod) + "/" + either);
            if (!on) return true;
        }
        return false;
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
