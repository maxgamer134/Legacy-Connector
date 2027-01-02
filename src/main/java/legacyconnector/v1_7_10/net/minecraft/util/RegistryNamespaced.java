package legacyconnector.v1_7_10.net.minecraft.util;

import java.util.Iterator;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Read-mostly facade over the modern registries, keyed by legacy names ({@code "minecraft:stone"},
 * {@code "modid:block_name"}) and legacy numeric ids.
 */
public class RegistryNamespaced extends RegistrySimple implements IObjectIntIterable {
    private final Function<String, Object> byName;
    private final Function<Object, String> nameOf;
    private final IntFunction<Object> byId;
    private final ToIntFunction<Object> idOf;
    private final Supplier<Iterator<Object>> all;
    /** The numeric id map (mods opened it with access transformers to read and assign ids). */
    protected ObjectIntIdentityMap underlyingIntegerMap;

    public RegistryNamespaced(Function<String, Object> byName, Function<Object, String> nameOf, IntFunction<Object> byId,
                              ToIntFunction<Object> idOf, Supplier<Iterator<Object>> all) {
        this.byName = byName;
        this.nameOf = nameOf;
        this.byId = byId;
        this.idOf = idOf;
        this.all = all;
        this.underlyingIntegerMap = new ObjectIntIdentityMap(byId, idOf);
        this.underlyingIntegerMap.onSwap = (old, replacement) -> {
            String name = nameOfEntry(old);
            if (name != null) recordSwap(name, old, replacement);
        };
        this.field_148758_b = new Inverse();
    }

    /** A registry of a mod's own: it keeps what is put into it and has nothing to do with the game's. */
    public RegistryNamespaced() {
        this(new Own());
    }

    private RegistryNamespaced(Own own) {
        this(own.byName::get, own.names::get, own::at, own::id, own::all);
        this.own = own;
    }

    /** What a mod's own registry holds; null for a view of the game's. */
    private Own own;

    private static final class Own {
        final java.util.Map<String, Object> byName = new java.util.HashMap<>();
        final java.util.Map<Object, String> names = new java.util.IdentityHashMap<>();
        final java.util.Map<Object, Integer> ids = new java.util.IdentityHashMap<>();
        final java.util.TreeMap<Integer, Object> byId = new java.util.TreeMap<>();

        synchronized void put(int id, String name, Object object) {
            byName.put(name, object);
            if (object == null) {
                byId.remove(id);
                return;
            }
            names.put(object, name);
            ids.put(object, id);
            byId.put(id, object);
        }

        synchronized Object at(int id) {
            return byId.get(id);
        }

        synchronized int id(Object object) {
            return ids.getOrDefault(object, -1);
        }

        synchronized Iterator<Object> all() {
            return new java.util.ArrayList<>(byId.values()).iterator();
        }
    }

    /** The numeric id map ({@link #underlyingIntegerMap}), for the layer's own code and tests. */
    public ObjectIntIdentityMap mcc$ids() {
        return underlyingIntegerMap;
    }

    /** The object -> name view of {@code registryObjects} (unnamed field of 1.7.10's registry, a BiMap there): live, writes rename. */
    public final java.util.Map<Object, Object> field_148758_b;

    private String nameOfEntry(Object object) {
        String replaced = replacementName(object);
        return replaced != null ? replaced : object == null ? null : nameOf.apply(object);
    }

    /** {@code replacement} takes over {@code old}'s name (and through it its id and item), as when a mod overwrote the entry. */
    private void recordSwap(String name, Object old, Object replacement) {
        String full = ensureNamespaced(name);
        Object original = REPLACED_BY.getOrDefault(old, old);
        if (original == replacement || REPLACED_BY.get(replacement) == original) return;
        REPLACED_BY.put(replacement, original);
        REPLACEMENT_NAMES.put(replacement, full);
        REPLACEMENT_BY_NAME.put(full, replacement);
        // a vanilla block or item swapped through the registry (LOTR's fence, leaves and cake, set into Blocks by reflection) stands
        // for the vanilla one: it places the vanilla block, and the world reads back as it; a subclass of a mod's block runs in its place
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaReplacement.adopt(replacement, original);
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.adopt(replacement, original);
    }

    private final class Inverse extends java.util.AbstractMap<Object, Object> implements com.google.common.collect.BiMap<Object, Object> {
        @Override
        public Object get(Object object) {
            return nameOfEntry(object);
        }

        @Override
        public boolean containsKey(Object object) {
            return get(object) != null;
        }

        @Override
        public Object put(Object object, Object name) {
            Object old = get(object);
            if (name != null) registryObjects.put(name, object);
            return old;
        }

        @Override
        public Object forcePut(Object object, Object name) {
            return put(object, name);
        }

        @Override
        public java.util.Set<Entry<Object, Object>> entrySet() {
            return ((com.google.common.collect.BiMap<Object, Object>) registryObjects).inverse().entrySet();
        }

        @Override
        public java.util.Set<Object> values() {
            return new java.util.LinkedHashSet<>(registryObjects.keySet());
        }

        @Override
        public com.google.common.collect.BiMap<Object, Object> inverse() {
            return (com.google.common.collect.BiMap<Object, Object>) registryObjects;
        }
    }

    public Object getObject(String name) {
        return mcc$held(name);
    }

    /** What the registry holds under a name, null for nothing; {@link #getObject(String)} may answer a default then. */
    protected final Object mcc$held(String name) {
        String full = ensureNamespaced(name);
        Object replacement = REPLACEMENT_BY_NAME.isEmpty() ? null : REPLACEMENT_BY_NAME.get(full);
        return replacement != null ? replacement : byName.apply(full);
    }

    /**
     * Entries a mod swapped in for an existing one by writing {@code registryObjects} and the id map (HEE's dragon egg: it replaces
     * the vanilla block's registry entry, id and Blocks field with its own subclass). The modern registries are frozen, so the new
     * object takes over the old one's name, id and item by these tables.
     */
    private static final java.util.Map<Object, Object> REPLACED_BY = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static final java.util.Map<Object, String> REPLACEMENT_NAMES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    /** Per registry: the block registry's replaced "minecraft:dragon_egg" must not answer the item registry's lookup of that name. */
    private final java.util.Map<String, Object> REPLACEMENT_BY_NAME = new java.util.concurrent.ConcurrentHashMap<>();

    /** The registered object that {@code replacement} stands in for, or null. */
    public static Object replacedBy(Object replacement) {
        return replacement == null || REPLACED_BY.isEmpty() ? null : REPLACED_BY.get(replacement);
    }

    public static String replacementName(Object replacement) {
        return replacement == null || REPLACEMENT_NAMES.isEmpty() ? null : REPLACEMENT_NAMES.get(replacement);
    }

    @Override
    public Object getObject(Object name) {
        return getObject(String.valueOf(name));
    }

    /**
     * Live name -> object view for code that reads {@code registryObjects} directly. Writes are accepted but only
     * visible through this map (the modern registries are not rewritten).
     */
    @Override
    public java.util.Map<Object, Object> createUnderlyingMap() {
        return new LiveMap();
    }

    /**
     * Live name -> object view for code that reads {@code registryObjects} directly; a BiMap like the legacy
     * HashBiMap. Writes are accepted but only visible through this map (the modern registries are not rewritten).
     */
    private final class LiveMap extends java.util.AbstractMap<Object, Object> implements com.google.common.collect.BiMap<Object, Object> {
        private final java.util.Map<Object, Object> overrides = new java.util.HashMap<>();

        @Override
        public Object get(Object key) {
            Object o = overrides.get(key);
            return o != null ? o : key == null ? null : byName.apply(ensureNamespaced(String.valueOf(key)));
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Object put(Object key, Object value) {
            Object old = get(key);
            overrides.put(key, value);
            if (old != null && value != null && old != value && key != null) recordSwap(String.valueOf(key), old, value);
            // the mod wrote the Blocks constant first, so the name answers its block already: now the registry holds it too
            else if (old != null && old == value) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.adopt(value, null);
            return old;
        }

        @Override
        public Object forcePut(Object key, Object value) {
            return put(key, value);
        }

        private java.util.Map<Object, Object> snapshot() {
            java.util.Map<Object, Object> m = new java.util.LinkedHashMap<>();
            for (Iterator<Object> it = all.get(); it.hasNext(); ) {
                Object o = it.next();
                String n = nameOf.apply(o);
                if (n != null) m.put(n, o);
            }
            m.putAll(overrides);
            return m;
        }

        @Override
        public java.util.Set<Entry<Object, Object>> entrySet() {
            return snapshot().entrySet();
        }

        @Override
        public java.util.Set<Object> values() {
            return new java.util.LinkedHashSet<>(snapshot().values());
        }

        @Override
        public com.google.common.collect.BiMap<Object, Object> inverse() {
            com.google.common.collect.BiMap<Object, Object> inv = com.google.common.collect.HashBiMap.create();
            snapshot().forEach((k, v) -> inv.forcePut(v, k));
            return inv;
        }
    }

    @Override
    public boolean containsKey(Object name) {
        return containsKey(String.valueOf(name));
    }

    public String getNameForObject(Object obj) {
        String n = nameOf.apply(obj);
        return n != null ? n : replacementName(obj);
    }

    public boolean containsKey(String name) {
        return mcc$held(name) != null;
    }

    public int getIDForObject(Object obj) {
        int id = underlyingIntegerMap.func_148747_b(obj);
        if (id < 0) {
            Object original = replacedBy(obj);
            if (original != null) return underlyingIntegerMap.func_148747_b(original);
        }
        return id;
    }

    public Object getObjectById(int id) {
        return mcc$held(id);
    }

    /** What the registry holds under a number, null for nothing. */
    protected final Object mcc$held(int id) {
        return underlyingIntegerMap.func_148745_a(id);
    }

    public boolean containsId(int id) {
        return byId.apply(id) != null;
    }

    private static boolean WARNED;

    public void addObject(int id, String name, Object obj) {
        if (own != null) {
            own.put(id, ensureNamespaced(name), obj);
            return;
        }
        // an object that is registered already, written again under its mod's own unprefixed name and a numeric id (MCreator: registerBlock, then
        // blockRegistry.addObject(id, name, block)): nothing to add, and the id must not read as a swap of the vanilla entry that holds it
        if (obj != null && name != null && nameOf.apply(obj) != null) {
            Object named = mcc$held(ensureNamespaced(name));
            if (named == obj) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.adopt(obj, null); // its Blocks constant was written first
            if (named == null || named == obj) return;
        }
        // an object put at a name or id another object holds is a swap (1.7.10's addObject wrote both tables), as through putObject
        Object held = name == null ? null : mcc$held(name);
        if (held == null) held = mcc$held(id);
        if (obj != null && held != null && held != obj) {
            String at = name != null ? name : nameOfEntry(held);
            if (at != null) {
                recordSwap(at, held, obj);
                return;
            }
        }
        // Mods re-register (often vanilla) entries under their own ids; the modern registries are frozen and are
        // filled through GameRegistry, so the write is dropped.
        if (!WARNED) {
            WARNED = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").info(
                    "A legacy mod wrote to a vanilla registry directly (e.g. {} as {}); such writes are ignored", name, obj);
        }
    }

    @Override
    public Iterator<Object> iterator() {
        return all.get();
    }

    protected static String ensureNamespaced(String name) {
        return name.indexOf(':') == -1 ? "minecraft:" + name : name;
    }
}
