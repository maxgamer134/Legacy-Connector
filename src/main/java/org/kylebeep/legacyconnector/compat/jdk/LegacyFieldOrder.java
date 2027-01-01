package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The order a legacy game class declared its fields in, from {@code legacyconnector/v<version>/field-order.txt}
 * ({@code tools/gen_field_order.py}). The shim declares its fields in another order, so mods that address a field by its position see the
 * wrong one: FML's index-based {@code ReflectionHelper} calls, and plain {@code getDeclaredFields()[n]} (SpeedsterHeroes reads
 * {@code EntityLivingBase} field 49, {@code isJumping}, to keep a running speedster on the ground).
 *
 * <p>A table whose first line is {@code # forge-order} holds the order of Forge's patched classes, the classes the mods ran on; only those
 * reorder {@link #declaredFields} (a vanilla-order table would move Forge's own fields). Each entry is {@code name:K}, K the first letter of
 * the field's descriptor and {@code s} after it for a static field. A field of the table the shim does not declare keeps its slot as a
 * stand-in of its kind that holds its value per object ({@code CoremodFields.standIn}, as fields legacy coremods added), so every later
 * index still names the right field; fields the shim declares on top (its bookkeeping) come last, in their own order.</p>
 *
 * <p>1.6.4 and older mods run on the 1.7.10 shim and count the fields of their own version: they get Forge 1.6.4's order (its own table,
 * keyed by the 1.7.10 class names; a 1.6.4 field 1.7.10 dropped is a stand-in), and for a class that table lacks the 1.7.10 order without
 * the fields 1.7 added to nearly every class ({@link #ADDED_IN_1_7}: log4j's {@code logger}, MCP's {@code __OBFID}). 1.5.2 and 1.4.7 mods
 * get Forge 1.5.2's and 1.4.7's own tables: 1.6 rewrote classes such as {@code StringTranslate}, whose field 1 was the {@code
 * translateTable} RedPower's {@code Config} reads; a class their table lacks answers as it does for a 1.6.4 mod. 1.2.5 mods (hosted as
 * 1.4.7 ones after their rename) get Forge 1.2.5's table: 1.3 to 1.4.7 rewrote {@code InventoryPlayer}, {@code RenderEngine}, {@code
 * RenderGlobal}, {@code EntityLiving} and {@code Minecraft}, whose field 1 was the static instance GuiAPI and AudioMod read.</p>
 */
public final class LegacyFieldOrder {
    private static final String[][] SHIMS = {
            {"legacyconnector.v1_12_2.", "1.12.2"}, {"legacyconnector_synth.v1_12_2.", "1.12.2"},
            {"legacyconnector.v1_7_10.", "1.7.10"}, {"legacyconnector_synth.v1_7_10.", "1.7.10"}};

    /** One class's fields: names, and per field its descriptor kind and whether it is static. */
    record Entry(String[] names, char[] kinds, boolean[] statics) {
    }

    private record Table(Map<String, Entry> entries, Map<String, String[]> names, boolean forge) {
    }

    private static final Map<String, Table> TABLES = new HashMap<>();

    private static final Field[] AS_DECLARED = new Field[0];

    private static final ClassValue<Field[]> ORDERED = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            Entry entry = forgeOrder(type);
            return entry == null ? AS_DECLARED : reorder(type, type.getDeclaredFields(), entry);
        }
    };

    /** Fields 1.7 added to the game classes that 1.6.4 and older did not have: their mods' indices do not count them. */
    static final java.util.Set<String> ADDED_IN_1_7 = java.util.Set.of("logger", "__OBFID");

    /** {@link #ORDERED} as a 1.6.4 and older mod counts it (the same array when nothing differs). */
    private static final ClassValue<Field[]> ORDERED_PRE_1_7 = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            Field[] all = ORDERED.get(type);
            if (all == AS_DECLARED) return AS_DECLARED;
            String[] legacy = legacyName(type);
            Entry old = legacy != null && legacy[0].equals("1.7.10") ? load("1.6.4").entries().get(legacy[1]) : null;
            if (old != null) {
                Field[] fields = reorder(type, type.getDeclaredFields(), old, name -> NotchNames.forwardName("1.6.4", type, name));
                return java.util.Arrays.equals(fields, all) ? all : fields;
            }
            Field[] kept = java.util.Arrays.stream(all).filter(f -> !ADDED_IN_1_7.contains(f.getName())).toArray(Field[]::new);
            return kept.length == all.length ? all : kept;
        }
    };

    /** The fields as a 1.5.2 mod counts them: Forge 1.5.2's order where its table has the class, else as for a 1.6.4 mod. */
    private static final ClassValue<Field[]> ORDERED_1_5_2 = ownVersion("1.5.2");

    /** The same for 1.4.7 mods, with Forge 1.4.7's table. */
    private static final ClassValue<Field[]> ORDERED_1_4_7 = ownVersion("1.4.7");

    /** The same for 1.2.5 mods, with Forge 1.2.5's table. */
    private static final ClassValue<Field[]> ORDERED_1_2_5 = ownVersion("1.2.5");

    private static ClassValue<Field[]> ownVersion(String version) {
        return new ClassValue<>() {
            @Override
            protected Field[] computeValue(Class<?> type) {
                Field[] pre17 = ORDERED_PRE_1_7.get(type);
                if (pre17 == AS_DECLARED) return AS_DECLARED;
                String[] legacy = legacyName(type);
                Entry own = legacy != null && legacy[0].equals("1.7.10") ? load(version).entries().get(legacy[1]) : null;
                // not in this version's table: the class did not exist in it (or declared no fields), so a mod of that version never
                // counted its fields; the 1.6.4 view is as good as any. A class that existed and changed is in the table.
                if (own == null) return pre17;
                String tables = version.equals("1.2.5") ? "1.4.7" : version; // 1.2.5 names its members through 1.4.7's
                Field[] fields = reorder(type, type.getDeclaredFields(), own, name -> NotchNames.forwardName(tables, type, name));
                return java.util.Arrays.equals(fields, pre17) ? pre17 : fields;
            }
        };
    }

    /** The versions whose {@code NetworkManager} was a class with fields of its own; from 1.3 on the game has the interface the layer has. */
    private static final java.util.Set<String> CONNECTION_WAS_A_CLASS = java.util.Set.of("1.0", "1.1", "1.2.3", "1.2.5");

    private static final Class<?> CONNECTION = legacyconnector.v1_6_4.net.minecraft.network.INetworkManager.class;

    /** 1.2.5's {@code NetworkManager.getDeclaredFields()} over the layer's interface: stand-ins, the remote address one live. */
    private static final ClassValue<Field[]> CONNECTION_FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            Entry entry = load("1.2.5").entries().get("net/minecraft/network/INetworkManager");
            return entry == null ? type.getDeclaredFields() : reorder(type, type.getDeclaredFields(), entry);
        }
    };

    /** Whether a 1.6.4 and older mod may see the class's fields in another order than a 1.7.10 mod: only then is the stack walked. */
    private static final ClassValue<Boolean> OLD_VIEW_DIFFERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Field[] ordered = ORDERED.get(type);
            return ORDERED_PRE_1_7.get(type) != ordered || ORDERED_1_5_2.get(type) != ordered || ORDERED_1_4_7.get(type) != ordered
                    || ORDERED_1_2_5.get(type) != ordered;
        }
    };

    private LegacyFieldOrder() {
    }

    /** The table of a legacy version ({@code 1.12.2}, {@code 1.7.10}): internal class name to field names; empty without one. */
    public static Map<String, String[]> table(String version) {
        return load(version).names();
    }

    /** Whether the version's table is in the order of Forge's patched classes. */
    public static boolean isForgeOrder(String version) {
        return load(version).forge();
    }

    /**
     * {@code type.getDeclaredFields()}, for a shim class of a game class whose version has a Forge-order table in the order Forge's class
     * declared them; any other class as the JVM answers.
     */
    public static Field[] declaredFields(Class<?> asked) {
        Class<?> type = gameClass(asked);
        if (type == CONNECTION) {
            String version = legacyconnector.v1_6_4.net.minecraft.util.Ids.sourceVersionOnStack();
            return version == null ? type.getDeclaredFields() : declaredFieldsAs(type, version);
        }
        Field[] ordered = ORDERED.get(type);
        if (ordered == AS_DECLARED) return type.getDeclaredFields();
        // asked only for a class an older version declared otherwise, and walks the stack: a 1.6.4 and older mod's call
        if (OLD_VIEW_DIFFERS.get(type)) {
            String version = legacyconnector.v1_6_4.net.minecraft.util.Ids.sourceVersionOnStack();
            if (version != null) ordered = view(type, version);
        }
        return ordered.clone();
    }

    /**
     * The game's class for an object of the layer: {@code ForgeRegistries.BIOMES.getClass()} was {@code ForgeRegistry}, which is abstract in the shim, so
     * the object is of a class of the layer's own whose fields say nothing to a mod.
     */
    private static Class<?> gameClass(Class<?> type) {
        if (!type.getName().startsWith("org.kylebeep.legacyconnector.v1_")) return type;
        Class<?> above = type.getSuperclass();
        return above != null && java.lang.reflect.Modifier.isAbstract(above.getModifiers()) && above.getName().startsWith("legacyconnector.v1_") ? above : type;
    }

    /** {@link #declaredFields} as a 1.6.4 and older mod sees it. */
    static Field[] declaredFieldsPre17(Class<?> type) {
        return declaredFieldsAs(type, "1.6.4");
    }

    /** {@link #declaredFields} as a mod of {@code version} (1.6.4, 1.5.2, 1.4.7 or 1.2.5) sees it. */
    static Field[] declaredFieldsAs(Class<?> type, String version) {
        Field[] ordered = view(type, version);
        return ordered == AS_DECLARED ? type.getDeclaredFields() : ordered.clone();
    }

    /**
     * The stand-in of a field the game's class declared under this name and the shim does not, or null. A mod that asks for it by name had it in every game
     * it ran in, so nothing catches the exception (LittleTiles reads {@code RenderGlobal.prevRenderSortX} each frame, GregTech's dummy world empties
     * {@code World.lightUpdateBlockList} in its constructor): it reads as its type's default and keeps what is written.
     */
    static Field absent(Class<?> type, String name) {
        Entry entry = name == null ? null : forgeOrder(type);
        if (entry == null) return null;
        for (int i = 0; i < entry.names().length; i++) {
            if (!entry.names()[i].equals(name)) continue;
            Field f = ORDERED.get(type)[i];
            return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f) ? f : null;
        }
        return null;
    }

    /** Whether the field, which the shim has per object, was static in the game of {@code version}. */
    static boolean wasStatic(Class<?> type, String name, String version) {
        String[] legacy = legacyName(type);
        Entry entry = legacy != null && legacy[0].equals("1.7.10") ? load(version.equals("1.3.2") ? "1.4.7" : version).entries().get(legacy[1]) : null; // as in view
        if (entry == null) return false;
        int at = java.util.Arrays.asList(entry.names()).indexOf(name);
        return at >= 0 && entry.statics()[at];
    }

    private static Field[] view(Class<?> type, String version) {
        if (type == CONNECTION && CONNECTION_WAS_A_CLASS.contains(version)) return CONNECTION_FIELDS.get(type).clone();
        return switch (version) {
            case "1.5.2" -> ORDERED_1_5_2.get(type);
            case "1.4.7", "1.3.2" -> ORDERED_1_4_7.get(type); // there is no table for 1.3.2
            case "1.2.5" -> ORDERED_1_2_5.get(type);
            default -> ORDERED_PRE_1_7.get(type);
        };
    }

    /** The names of a table entry as a 1.6.4 and older mod counts them: without {@link #ADDED_IN_1_7}. */
    public static String[] withoutAddedIn17(String[] order) {
        return java.util.Arrays.stream(order).filter(n -> !ADDED_IN_1_7.contains(n)).toArray(String[]::new);
    }

    /** The legacy version and internal game class name of a shim class, or null for any other class. */
    /** The names of the fields the original of this shim class declared, or null when it is no game class or the version's table does not have it. */
    public static String[] fieldNames(Class<?> type) {
        String[] legacy = legacyName(type);
        return legacy == null ? null : table(legacy[0]).get(legacy[1]);
    }

    static String[] legacyName(Class<?> type) {
        String name = type.getName();
        for (String[] shim : SHIMS) {
            if (name.startsWith(shim[0]) && name.startsWith("net.minecraft.", shim[0].length())) {
                return new String[] {shim[1], name.substring(shim[0].length()).replace('.', '/')};
            }
        }
        return null;
    }

    private static Entry forgeOrder(Class<?> type) {
        String[] legacy = legacyName(type);
        if (legacy == null) return null;
        Table table = load(legacy[0]);
        return table.forge() ? table.entries().get(legacy[1]) : null;
    }

    static Field[] reorder(Class<?> owner, Field[] raw, Entry entry) {
        return reorder(owner, raw, entry, null);
    }

    /** @param renamed the 1.7.10 name of a field an older version's table names, or null; null for a version's own classes */
    private static Field[] reorder(Class<?> owner, Field[] raw, Entry entry, java.util.function.UnaryOperator<String> renamed) {
        java.util.Set<String> listed = renamed == null ? null : new java.util.HashSet<>(java.util.Arrays.asList(entry.names()));
        Map<String, Field> byName = new LinkedHashMap<>();
        for (Field f : raw) byName.putIfAbsent(f.getName(), f);
        List<Field> out = new ArrayList<>(raw.length);
        for (int i = 0; i < entry.names().length; i++) {
            String name = entry.names()[i];
            Field f = byName.get(name);
            Field other = f == null ? null : otherSort(owner, name, f, entry.kinds()[i]);
            if (other != null) {
                out.add(other);
                continue;
            }
            f = byName.remove(name);
            if (f == null && renamed != null) f = underNewName(owner, name, entry.kinds()[i], renamed, listed, byName);
            if (f == null) {
                String desc = entry.kinds()[i] == 'L' ? "Ljava/lang/Object;" : String.valueOf(entry.kinds()[i]);
                f = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.standIn(owner, name, desc, entry.statics()[i]);
            }
            out.add(f);
        }
        out.addAll(byName.values());
        return out.toArray(new Field[0]);
    }

    /**
     * The layer's field for one an older version's table names and no class of the layer has under that name: 1.4.7's {@code Block.blockSteel} is the facade's
     * {@code blockIron}, by the same forward tables the loader renames a mod's direct reads with. Null when the name is there as it is, when the new name has
     * its own place in the table, or when nothing of the right sort answers to it (the place stays a stand-in under the old name).
     */
    private static Field underNewName(Class<?> owner, String name, char kind, java.util.function.UnaryOperator<String> renamed, java.util.Set<String> listed,
            Map<String, Field> byName) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.virtual(owner, name) != null
                || org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(owner, name) != null) return null;
        String now = renamed.apply(name);
        if (now == null || listed.contains(now)) return null;
        boolean primitive = kind != 'L';
        Field shim = byName.get(now);
        if (shim != null) return shim.getType().isPrimitive() == primitive ? byName.remove(now) : null;
        Field live = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.virtual(owner, now);
        if (live == null) live = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(owner, now);
        return live != null && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(live).isPrimitive() == primitive ? live : null;
    }

    /**
     * The facade's stand-in where the shim's field of this name is of the other sort than the class declared (1.6.4's {@code Block.lightOpacity} is the static
     * {@code int[]} table, 1.7.10's the block's own {@code int}); null to keep the shim's field.
     */
    private static Field otherSort(Class<?> owner, String name, Field shim, char kind) {
        boolean primitive = kind != 'L';
        if (shim.getType().isPrimitive() == primitive) return null;
        Field facade = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(owner, name);
        return facade != null && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(facade).isPrimitive() == primitive ? facade : null;
    }

    static Entry parse(String[] tokens, int from) {
        int n = tokens.length - from;
        String[] names = new String[n];
        char[] kinds = new char[n];
        boolean[] statics = new boolean[n];
        for (int i = 0; i < n; i++) {
            String t = tokens[from + i];
            int colon = t.indexOf(':');
            names[i] = colon < 0 ? t : t.substring(0, colon);
            kinds[i] = colon < 0 || colon + 1 >= t.length() ? 'L' : t.charAt(colon + 1);
            statics[i] = colon >= 0 && t.endsWith("s") && t.length() > colon + 2;
        }
        return new Entry(names, kinds, statics);
    }

    private static synchronized Table load(String version) {
        Table table = TABLES.get(version);
        if (table != null) return table;
        Map<String, Entry> entries = new HashMap<>();
        Map<String, String[]> names = new HashMap<>();
        boolean forge = false;
        String path = "/legacyconnector/v" + version.replace('.', '_') + "/field-order.txt";
        try (InputStream in = LegacyFieldOrder.class.getResourceAsStream(path)) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (line.startsWith("#")) {
                        forge |= line.startsWith("# forge-order");
                        continue;
                    }
                    String[] p = line.trim().split(" ");
                    if (p.length < 2) continue;
                    Entry entry = parse(p, 1);
                    entries.put(p[0], entry);
                    names.put(p[0], entry.names());
                }
            }
        } catch (IOException ignored) {
            // no table: the shim's declaration order
        }
        table = new Table(entries, names, forge);
        TABLES.put(version, table);
        return table;
    }
}
