package org.kylebeep.legacyconnector.vb1_7_3;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reflection of b1.7.3 mods on vanilla classes. ModLoader's {@code getPrivateValue(Class, Object, int)} takes the index of a declared
 * field and {@code getPrivateValue(Class, Object, String)} its obfuscated name (IndustrialCraft 2 reads {@code BlockFire}'s field 0, the
 * fire-spread table; Portal Gun writes {@code Achievement}'s field 3). The vanilla classes here are the shim's or the synthesizer's, with
 * other fields and names, so both are looked up in b1.7.3's own field list ({@code field-order.tsv}: declaration order, readable name,
 * client and server obfuscated names) and the field is then found by its readable name.
 */
public final class ReflectionB173 {
    private static final String SHIM = "legacyconnector.vb1_7_3.";
    private static final String SYNTH = "legacyconnector_synth.vb1_7_3.";

    /** One declared field of a b1.7.3 class: readable, client and server name. */
    private record Entry(String named, String client, String server) {}

    private static volatile Map<String, List<Entry>> fields;

    private ReflectionB173() {}

    /** The b1.7.3 class name ({@code net/minecraft/block/FireBlock}) of a shim or synthesized class, or null. */
    static String legacyName(Class<?> type) {
        String n = type.getName();
        if (n.startsWith(SHIM)) return n.substring(SHIM.length()).replace('.', '/');
        if (n.startsWith(SYNTH)) return n.substring(SYNTH.length()).replace('.', '/');
        return null;
    }

    /** The field {@code getDeclaredFields()[index]} was in b1.7.3; for mod classes, the class's own declared field at that index. */
    public static Field field(Class<?> owner, int index) throws NoSuchFieldException {
        String legacy = legacyName(owner);
        if (legacy != null) {
            List<Entry> list = table().get(legacy);
            if (list != null && index >= 0 && index < list.size()) return byName(owner, list.get(index).named());
        }
        Field[] declared = owner.getDeclaredFields();
        if (index < 0 || index >= declared.length) throw new NoSuchFieldException(owner.getName() + " has no field #" + index);
        return declared[index];
    }

    /** A declared field by its readable or obfuscated (client or server) b1.7.3 name, or a mod class's own field of that name. */
    public static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        String legacy = legacyName(owner);
        if (legacy != null) {
            List<Entry> list = table().get(legacy);
            if (list != null) {
                for (Entry e : list) if (e.named().equals(name)) return byName(owner, e.named());
                Entry entry = obfuscated(list, name, org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat::betaServerNames);
                if (entry != null) return byName(owner, entry.named());
            }
        }
        return owner.getDeclaredField(name);
    }

    /** The readable name of the field a mod means by {@code name}, or null; {@code server}: whether the mod was built against the dedicated server. */
    static String readable(String legacy, String name, boolean server) {
        Entry entry = obfuscated(table().getOrDefault(legacy, List.of()), name, () -> server);
        return entry == null ? null : entry.named();
    }

    /** Client and server gave the same letters to different fields (126 of the entity classes'), so the side the asking mod was built for decides. */
    private static Entry obfuscated(List<Entry> list, String name, java.util.function.BooleanSupplier server) {
        Entry client = null, onServer = null;
        for (Entry e : list) {
            if (client == null && e.client().equals(name)) client = e;
            if (onServer == null && e.server().equals(name)) onServer = e;
        }
        if (client == null || onServer == null || client == onServer) return client != null ? client : onServer;
        return server.getAsBoolean() ? onServer : client;
    }

    /** What {@code Field.getName()} said in b1.7.3 of a vanilla class's field: its obfuscated (client) name, the literal a mod may compare by identity. */
    public static String name(Field field) {
        String legacy = legacyName(field.getDeclaringClass());
        String own = field.getName();
        if (legacy == null) return own;
        String named = own.startsWith("mcc$reflect$") ? own.substring("mcc$reflect$".length()) : own;
        for (Entry e : table().getOrDefault(legacy, List.of())) if (e.named().equals(named) && !e.client().equals("-")) return e.client().intern();
        return own;
    }

    /** "readable owner.obfuscated name" to the readable names of its overloads, both sides. */
    private static volatile Map<String, List<String>> methods;

    /** A declared method by its obfuscated b1.7.3 name (on the class, or here on a superclass of the layer's), or null. */
    public static java.lang.reflect.Method method(Class<?> owner, String name, Class<?>... types) {
        String legacy = legacyName(owner);
        if (legacy == null || name.length() > 3) return null;
        for (String named : methodTable().getOrDefault(legacy + "." + name, List.of())) {
            for (Class<?> c = owner; c != null && legacyName(c) != null; c = c.getSuperclass()) {
                try {
                    return c.getDeclaredMethod(named, types);
                } catch (NoSuchMethodException e) {
                    // another overload, or higher up
                }
            }
        }
        return null;
    }

    private static Map<String, List<String>> methodTable() {
        Map<String, List<String>> t = methods;
        if (t != null) return t;
        synchronized (ReflectionB173.class) {
            if (methods != null) return methods;
            t = new HashMap<>();
            Map<String, String> classes = new HashMap<>();
            // the loader's own table, which the game layer sees through its parent loaders; classes come before members in it or not: two passes
            List<String[]> rows = new ArrayList<>();
            for (ClassLoader loader : new ClassLoader[] {ReflectionB173.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ClassLoader.getSystemClassLoader()}) {
                if (loader == null || !rows.isEmpty()) continue;
                try (InputStream in = loader.getResourceAsStream("legacyconnector/mappings/b1.7.3/official-named.tsv")) {
                    if (in == null) continue;
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    for (String l = r.readLine(); l != null; l = r.readLine()) {
                        String[] p = l.split("\t");
                        if (p[0].equals("C") && p.length >= 4) classes.put(p[1] + p[2], p[3]);
                        else if (p[0].equals("M") && p.length >= 6) rows.add(p);
                    }
                } catch (IOException e) {
                    // the next loader
                }
            }
            for (String[] p : rows) {
                String owner = classes.getOrDefault(p[1] + p[2], p[2]);
                List<String> names = t.computeIfAbsent(owner + "." + p[3], k -> new ArrayList<>(2));
                if (!names.contains(p[5])) names.add(p[5]);
            }
            return methods = t;
        }
    }

    private static final Map<String, Field> CONSTANTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The vanilla {@code Block}/{@code Item} constant ({@code Block.FARMLAND}), which the layer serves at run time instead of as a declared field, or null
     * when it is none. Mods that replaced a vanilla block cleared its id, built their own there and wrote the constant.
     */
    private static Field constant(Class<?> owner, String named) {
        String legacy = legacyName(owner);
        boolean blocks = "net/minecraft/block/Block".equals(legacy);
        if (!blocks && !"net/minecraft/item/Item".equals(legacy) || VanillaB173.constantId(blocks, named) < 0) return null;
        return CONSTANTS.computeIfAbsent(legacy + "." + named, k -> org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.constant(legacy, named,
                () -> VanillaB173.constant(blocks, named), value -> VanillaB173.assignConstant(blocks, named, value)));
    }

    /** {@code owner.getDeclaredFields()}: for {@code Block} and {@code Item} in Beta's order and with the vanilla constants, which mods look through for the one to replace. */
    public static Field[] declaredFields(Class<?> owner) {
        Field[] own = owner.getDeclaredFields();
        String legacy = legacyName(owner);
        if (!"net/minecraft/block/Block".equals(legacy) && !"net/minecraft/item/Item".equals(legacy)) return own;
        Map<String, Field> left = new java.util.LinkedHashMap<>();
        for (Field f : own) left.put(f.getName(), f);
        List<Field> out = new ArrayList<>();
        for (Entry e : table().getOrDefault(legacy, List.of())) {
            Field f = left.remove(e.named());
            if (f == null) f = constant(owner, e.named());
            if (f != null) out.add(f);
        }
        out.addAll(left.values());
        return out.toArray(new Field[0]);
    }

    /** The field of that name on the class or the shim/synthesized classes above it (a field may live on a superclass here). */
    private static Field byName(Class<?> owner, String named) throws NoSuchFieldException {
        // whoever reads the recipe lists this way sees them complete, as through their getters
        if (named.equals("recipes")) {
            if (owner == legacyconnector.vb1_7_3.net.minecraft.recipe.CraftingRecipeManager.class) legacyconnector.vb1_7_3.net.minecraft.recipe.CraftingRecipeManager.INSTANCE.mcc$fill();
            if (owner == legacyconnector.vb1_7_3.net.minecraft.recipe.SmeltingRecipeManager.class) legacyconnector.vb1_7_3.net.minecraft.recipe.SmeltingRecipeManager.INSTANCE.mcc$fill();
        }
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            // a shim field whose reflected value differs from the declared one (the scoped Minecraft instance) publishes a stand-in
            try {
                return c.getDeclaredField("mcc$reflect$" + named);
            } catch (NoSuchFieldException ignored) {
                // no stand-in
            }
            try {
                return c.getDeclaredField(named);
            } catch (NoSuchFieldException e) {
                if (legacyName(c) == null) break;
            }
        }
        Field constant = constant(owner, named);
        if (constant != null) return constant;
        throw new NoSuchFieldException(owner.getName() + "." + named + " (the layer does not provide this b1.7.3 field yet)");
    }

    private static Map<String, List<Entry>> table() {
        Map<String, List<Entry>> t = fields;
        if (t != null) return t;
        synchronized (ReflectionB173.class) {
            if (fields != null) return fields;
            t = new HashMap<>();
            try (InputStream in = ReflectionB173.class.getResourceAsStream("/legacyconnector/b1.7.3/field-order.tsv")) {
                if (in != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    for (String l = r.readLine(); l != null; l = r.readLine()) {
                        if (l.isEmpty() || l.charAt(0) == '#') continue;
                        String[] p = l.split("\t");
                        List<Entry> list = new ArrayList<>(p.length - 1);
                        for (int i = 1; i < p.length; i++) {
                            String[] n = p[i].split("\\|", -1);
                            list.add(new Entry(n[0], n.length > 1 ? n[1] : "-", n.length > 2 ? n[2] : "-"));
                        }
                        t.put(p[0], list);
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("cannot read field-order.tsv", e);
            }
            return fields = t;
        }
    }
}
