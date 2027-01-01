package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The run-time half of the loader's enum extension pass ({@code EnumExtensions1201}): Forge 1.20.1's {@code create} of an extensible enum made the
 * constant with the mod's arguments; on NeoForge 1.21.1 the constant was declared ahead with placeholder arguments (the jar's enum extension file).
 * When the mod's call runs, the helper looks the declared constant up by its field name (the loader rewrote the call's constant name to it) and
 * writes the mod's arguments into the fields the 1.20.1 constructor filled, so the constant behaves as the mod's own.
 */
public final class EnumBind {
    private EnumBind() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enums");
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The constant the jar declared under that field name, or null (no declaration: a computed name, or a jar translated before the pass existed). */
    public static <E extends Enum<E>> E declared(Class<E> type, String field) {
        for (E e : type.getEnumConstants()) if (e.name().equals(field)) return e;
        // a name the mod computed through its own wrapper ("make(name)" calling create(prefix(name).toString(), ...)): the loader declared the constant
        // from the wrapper's caller, under MODID_name (EnumExtensions1201.fieldName); the namespaced name the helper is handed here maps onto it
        String namespaced = namespacedField(field);
        if (namespaced != null) for (E e : type.getEnumConstants()) if (e.name().equals(namespaced)) return e;
        String renamed = renamedField(originalNames(), type.getName().replace('.', '/'), field);
        if (renamed != null) for (E e : type.getEnumConstants()) if (e.name().equals(renamed)) return e;
        // a wrapper that changes the case on the way ("MODID_" + name.toUpperCase()): the loader declared MODID_name from the caller's constant
        if (field != null) {
            E found = null;
            for (E e : type.getEnumConstants()) {
                // only a declared MODID_name (it keeps the caller's lower case); a game constant (all upper case) is never picked this way
                if (!e.name().equalsIgnoreCase(field) || e.name().equals(e.name().toUpperCase(java.util.Locale.ROOT))) continue;
                if (found != null) return null; // two constants differ only by case: no guess
                found = e;
            }
            return found;
        }
        return null;
    }

    /** The field the loader declares for a constant name of the mod {@code modId}: the name itself when it starts with the mod id, else {@code MODID_name}. */
    public static String field(String name, String modId) {
        if (name == null || name.toLowerCase(java.util.Locale.ROOT).startsWith(modId.toLowerCase(java.util.Locale.ROOT))) return name;
        return namespacedField(modId + ":" + name);
    }

    /**
     * {@code valueOf(name)} of an enum mods extend, asked by the mod {@code modId}: the constant that mod created under the name, else the enum's own,
     * else the one another mod created under it. As on Forge, a name nobody has is an {@link IllegalArgumentException}.
     */
    public static <E extends Enum<E>> E valueOf(String name, Class<E> type, String modId) {
        // models ask every frame
        Lookup key = new Lookup(type, name, modId);
        Enum<?> found = LOOKUPS.get(key);
        if (found == null) LOOKUPS.put(key, found = valueOf(name, type, modId, originalNames()));
        return type.cast(found);
    }

    private record Lookup(Class<?> type, String name, String modId) {}

    private static final Map<Lookup, Enum<?>> LOOKUPS = new ConcurrentHashMap<>();

    static <E extends Enum<E>> E valueOf(String name, Class<E> type, String modId, Map<String, String> names) {
        if (name != null) {
            String own = name.isEmpty() ? null : field(name, modId);
            E[] constants = type.getEnumConstants();
            for (E e : constants) if (e.name().equals(own)) return e;
            for (E e : constants) if (e.name().equals(name)) return e;
            String other = renamedField(names, type.getName().replace('.', '/'), name);
            for (E e : constants) if (e.name().equals(other)) return e;
        }
        return Enum.valueOf(type, name);
    }

    private static volatile Map<String, String> originalNames;

    /**
     * The name the mod passed for a constant whose name the loader rewrote to its declared field ({@code EnumExtensions1201.NAMES} in each translated
     * jar), or null when the field is the mod's own name. Forge's constant answered that name from {@code name()}.
     */
    public static String originalName(Class<?> type, String field) {
        return originalNames().get(type.getName().replace('.', '/') + "\t" + field);
    }

    private static Map<String, String> originalNames() {
        Map<String, String> names = originalNames;
        if (names == null) {
            if (net.neoforged.fml.ModList.get() == null) return Map.of();   // asked before the mods are listed: read them when they are
            originalNames = names = readOriginalNames();
        }
        return names;
    }

    /** The field the loader declared for a name a mod passes to {@code create}; null when there is none, or when several mods use that name. */
    static String renamedField(Map<String, String> names, String type, String name) {
        String found = null;
        for (Map.Entry<String, String> e : names.entrySet()) {
            if (!e.getValue().equals(name) || !e.getKey().startsWith(type + "\t")) continue;
            if (found != null) return null;
            found = e.getKey().substring(type.length() + 1);
        }
        return found;
    }

    private static Map<String, String> readOriginalNames() {
        Map<String, String> out = new ConcurrentHashMap<>();
        net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
        if (mods == null) return out;
        for (net.neoforged.neoforgespi.language.IModFileInfo info : mods.getModFiles()) {
            java.nio.file.Path p = info.getFile().findResource("META-INF", "legacyconnector", "enum-names.tsv");
            if (!java.nio.file.Files.isRegularFile(p)) continue;
            try {
                for (String line : java.nio.file.Files.readAllLines(p)) {
                    String[] cols = line.split("\t");
                    if (cols.length == 3) out.putIfAbsent(cols[0] + "\t" + cols[1], cols[2]);
                }
            } catch (java.io.IOException | RuntimeException ex) {
                // a damaged list only loses its names: the constants answer their declared field
            }
        }
        return out;
    }

    /** {@code "modid:name"} as the loader names its declared constant ({@code MODID_name}, other characters as {@code _}), or null for another name. */
    static String namespacedField(String name) {
        int colon = name == null ? -1 : name.indexOf(':');
        if (colon <= 0 || colon == name.length() - 1) return null;
        String raw = name.substring(0, colon).toUpperCase(java.util.Locale.ROOT) + "_" + name.substring(colon + 1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            out.append(i == 0 ? (Character.isJavaIdentifierStart(c) ? c : '_') : (Character.isJavaIdentifierPart(c) ? c : '_'));
        }
        return out.toString();
    }

    /** Writes a field the enum's constructor fills (final: set reflectively, once, before the game reads it). */
    public static void set(Enum<?> constant, String field, Object value) {
        Class<?> owner = constant.getDeclaringClass();
        Field f = FIELDS.computeIfAbsent(owner.getName() + "#" + field, k -> {
            try {
                Field found = owner.getDeclaredField(field);
                found.setAccessible(true);
                return found;
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new IllegalStateException("Legacy Connector: " + owner.getName() + " has no field " + field, e);
            }
        });
        try {
            f.set(constant, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Legacy Connector: cannot set " + owner.getName() + "." + field, e);
        }
    }

    /**
     * A {@code create} call without a declared constant: the enum cannot grow at run time on NeoForge, so the nearest existing constant stands in. This
     * is an approximation and is reported as an error once per name, so it is never silent.
     */
    public static <E extends Enum<E>> E undeclared(Class<E> type, String name, E standIn) {
        if (REPORTED.add(type.getName() + "." + name)) LOG.error(
                "Legacy Connector: {}.create(\"{}\") was not declared to NeoForge's enum extender (its name is not a constant in the mod's code); "
                        + "{} stands in and the mod's own values are not used", type.getSimpleName(), name, standIn);
        return standIn;
    }
}
