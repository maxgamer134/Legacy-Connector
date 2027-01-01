package legacyconnector.v1_12_2.net.minecraftforge.registries;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** The registry implementation mods cast to for numeric ids (ids are the registration order here). */
public abstract class ForgeRegistry<V extends IForgeRegistryEntry<V>> implements IForgeRegistryInternal<V>, IForgeRegistryModifiable<V> {
    /** The builder's dummy factory, used by Forge registry placeholder lifecycle code. */
    private final IForgeRegistry.DummyFactory<V> dummyFactory;

    protected ForgeRegistry() { this(null); }

    protected ForgeRegistry(IForgeRegistry.DummyFactory<V> factory) {
        this.dummyFactory = factory;
    }

    /** The builder's add callbacks (called after each registration). */
    private final java.util.List<IForgeRegistry.AddCallback<V>> mcc$addCallbacks = new java.util.concurrent.CopyOnWriteArrayList<>();

    public void mcc$addCallback(IForgeRegistry.AddCallback<V> callback) {
        if (callback != null) mcc$addCallbacks.add(callback);
    }

    /** The builder's default key: its entry answers for unknown names, numbers and values. Null for none. */
    public ResourceLocation mcc$defaultKey;

    /** The builder's validate callbacks (called for each entry once the mods are loaded). */
    private final java.util.List<IForgeRegistry.ValidateCallback<V>> mcc$validateCallbacks = new java.util.concurrent.CopyOnWriteArrayList<>();

    public void mcc$addValidate(IForgeRegistry.ValidateCallback<V> callback) {
        if (callback != null) mcc$validateCallbacks.add(callback);
    }

    /** Forge's {@code validateContent}: every entry is shown to the validate callbacks, which throw for one that is not right. */
    public void mcc$validate() {
        if (mcc$validateCallbacks.isEmpty()) return;
        for (java.util.Map.Entry<ResourceLocation, V> entry : java.util.List.copyOf(getEntries())) {
            V value = entry.getValue();
            int id = getID(value);
            for (IForgeRegistry.ValidateCallback<V> c : mcc$validateCallbacks) {
                try {
                    c.onValidate(this, RegistryManager.ACTIVE, id, entry.getKey(), value);
                } catch (AbstractMethodError e) {
                    if (mcc$implemented(c, "onValidate", IForgeRegistryInternal.class, RegistryManager.class, int.class, ResourceLocation.class, IForgeRegistryEntry.class)) throw e;
                    mcc$validateCallbacks.remove(c);
                    mcc$oldShape("validate", c);
                }
            }
        }
    }

    /** Tells the add callbacks about a registered entry. */
    protected void mcc$added(V value) {
        if (mcc$addCallbacks.isEmpty()) return;
        for (IForgeRegistry.AddCallback<V> c : mcc$addCallbacks) {
            try {
                c.onAdd(this, RegistryManager.ACTIVE, getID(value), value, null);
            } catch (AbstractMethodError e) {
                if (mcc$implemented(c, "onAdd", IForgeRegistryInternal.class, RegistryManager.class, int.class, IForgeRegistryEntry.class, IForgeRegistryEntry.class)) throw e;
                mcc$addCallbacks.remove(c);
                mcc$oldShape("add", c);
            }
        }
    }

    /** Whether the callback has the 1.12.2 method: an error of that kind came from inside it then, and is the mod's. */
    static boolean mcc$implemented(Object callback, String name, Class<?>... params) {
        try {
            return !java.lang.reflect.Modifier.isAbstract(org.kylebeep.legacyconnector.util.Declared.publicMethod(callback.getClass(), name, params).getModifiers());
        } catch (NoSuchMethodException e) {
            return false;
        } catch (LinkageError e) {
            return true; // unknown: the error is told rather than hidden
        }
    }

    /** A callback of an older Forge the loader has no bridge for: the registry works without it, as long as the mod does not need what it did. */
    static void mcc$oldShape(String kind, Object callback) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("The {} callback {} of a mod's registry has a shape older than 1.12 and is not called", kind, callback.getClass().getName());
    }

    /** Declared here, as in Forge: mods' mixins hook it (and cancel it, to keep an entry out). */
    @Override
    public void register(V value) {
        mcc$register(value);
    }

    protected void mcc$register(V value) {}

    /** The registry takes nothing more: Forge froze all of them when the mods were loaded. */
    public void freeze() {}

    /** Runs a write to one of the tables, which was no registration in Forge and asked for no lock. */
    protected void mcc$unasked(Runnable write) { write.run(); }

    public abstract int getID(V value);

    public abstract int getID(ResourceLocation name);

    public abstract V getValue(int id);

    // ------------------------------------------------------------------ 1.12's private tables (mods read and edit them by reflection)
    // Live views over the registry: they read it on every call, and writes register (put) or remove (remove) entries, as 1.12's register
    // and remove kept these maps. Aliases, overrides and slave maps are stores of their own; aliases answer getValue (see Registries1122).

    /** Phantom: entries by numeric id. */
    @Deprecated private com.google.common.collect.BiMap<Integer, V> ids;
    /** Phantom: entries by registry name. */
    @Deprecated private com.google.common.collect.BiMap<ResourceLocation, V> names;
    /** Phantom: the numbers that are taken. */
    @Deprecated private java.util.BitSet availabilityMap;
    /** Phantom: entries by owner (here: by registry name). */
    @Deprecated private com.google.common.collect.BiMap<Object, V> owners;
    /** Name aliases: an old name answers the entry of the new one. */
    private final java.util.Map<ResourceLocation, ResourceLocation> aliases = new java.util.concurrent.ConcurrentHashMap<>();
    /** The aliases as they are now, old name to new. */
    public java.util.Map<ResourceLocation, ResourceLocation> mcc$aliases() {
        return java.util.Map.copyOf(aliases);
    }

    /** An open world's name for what is called {@code to} now (Forge: {@code addAlias}); a name with an entry of its own keeps it. */
    public boolean mcc$alias(ResourceLocation from, ResourceLocation to) {
        if (from.equals(to) || from.equals(mcc$dealias(to))) return false;
        aliases.put(from, to);
        return true;
    }

    public void mcc$unalias(ResourceLocation from) {
        aliases.remove(from);
    }

    /** Whether Forge kept the names of its entries in the world ({@code RegistryBuilder.disableSaving}). */
    public boolean mcc$saved = true;
    /** The builder's missing factory: what stands in for a name of the world that no mod registers. */
    public IForgeRegistry.MissingFactory<V> mcc$missing;

    /** Entries replaced by a later registration under the same name. */
    private final com.google.common.collect.Multimap<ResourceLocation, V> overrides =
            com.google.common.collect.Multimaps.synchronizedMultimap(com.google.common.collect.ArrayListMultimap.create());
    /** Phantom: the slave maps the registry's callbacks keep (IForgeRegistryInternal.setSlaveMap). */
    @Deprecated private java.util.Map<ResourceLocation, ?> slaves;

    /** The name an alias stands for (followed to the end of a chain), or the name itself. */
    public ResourceLocation mcc$dealias(ResourceLocation name) {
        ResourceLocation n = name;
        for (int i = 0; i < 16 && n != null && aliases.containsKey(n); i++) n = aliases.get(n);
        return n;
    }

    /** Records the entry that a new registration under the same name replaces (1.12's overrides). */
    protected void mcc$overridden(ResourceLocation name, V old) {
        if (name != null && old != null) overrides.put(name, old);
    }

    /**
     * Whether the numbers of this registry are a store of their own, as Forge's {@code ids} was beside {@code names}: a mod that writes an entry into
     * both chooses its number, and one that takes it out of the names first still finds the number. The others number their entries themselves.
     */
    protected boolean mcc$numberStore() { return false; }

    /** The entries by number, for a registry with {@link #mcc$numberStore}. */
    protected com.google.common.collect.BiMap<Integer, V> mcc$numbers() { return com.google.common.collect.HashBiMap.create(); }

    /** The numbers that are taken: the bits themselves, for a registry with {@link #mcc$numberStore}. */
    protected java.util.BitSet mcc$taken() { return new java.util.BitSet(); }

    protected void mcc$setNumber(int id, V value) {}

    protected void mcc$dropNumber(int id) {}

    /** The entry comes into the names alone: it has no number until one is written for it. */
    protected void mcc$nameOnly(V value) {}

    /** Takes the entry out of the names alone. */
    protected void mcc$dropName(ResourceLocation name) { mcc$unasked(() -> remove(name)); }

    /** A write to one of the tables: registers the entry under the name (it keeps a name it already has). */
    private static <V extends IForgeRegistryEntry<V>> void mcc$put(ForgeRegistry<V> r, ResourceLocation name, V value) {
        if (value == null) return;
        try {
            if (value.getRegistryName() == null && name != null) value.setRegistryName(name);
            if (!r.containsValue(value)) r.mcc$unasked(() -> r.register(value));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").warn("A mod's write to a registry table was refused: {}", e.toString());
        }
    }

    private static <V extends IForgeRegistryEntry<V>> void mcc$remove(ForgeRegistry<V> r, ResourceLocation name) {
        if (name == null) return;
        try {
            r.mcc$unasked(() -> r.remove(name));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").warn("A mod's removal from a registry table was refused: {}", e.toString());
        }
    }

    private static <V extends IForgeRegistryEntry<V>> com.google.common.collect.BiMap<Integer, V> mcc$idTable(ForgeRegistry<V> r) {
        com.google.common.collect.BiMap<Integer, V> out = com.google.common.collect.HashBiMap.create();
        for (V v : r.getValues()) {
            int id = r.getID(v);
            if (id >= 0 && !out.containsValue(v)) out.forcePut(id, v);
        }
        return out;
    }

    private static <V extends IForgeRegistryEntry<V>> com.google.common.collect.BiMap<ResourceLocation, V> mcc$nameTable(ForgeRegistry<V> r) {
        com.google.common.collect.BiMap<ResourceLocation, V> out = com.google.common.collect.HashBiMap.create();
        for (var e : r.getEntries()) if (e.getKey() != null && e.getValue() != null && !out.containsValue(e.getValue())) out.forcePut(e.getKey(), e.getValue());
        return out;
    }

    public static <V extends IForgeRegistryEntry<V>> com.google.common.collect.BiMap<Integer, V> mcc$get$ids(ForgeRegistry<V> r) {
        if (r.mcc$numberStore()) {
            return org.kylebeep.legacyconnector.core.LiveMaps.biMap(r::mcc$numbers, (id, v) -> {
                if (id != null && v != null) r.mcc$setNumber(id, v);
            }, r::mcc$dropNumber);
        }
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(() -> mcc$idTable(r), (id, v) -> mcc$put(r, null, v), id -> {
            V v = r.getValue(id);
            if (v != null && r.getID(v) == id) mcc$remove(r, v.getRegistryName()); // not the default entry, which answers for an unknown number
        });
    }

    public static <V extends IForgeRegistryEntry<V>> com.google.common.collect.BiMap<ResourceLocation, V> mcc$get$names(ForgeRegistry<V> r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(() -> mcc$nameTable(r), (name, v) -> {
            boolean named = v != null && !r.containsValue(v);
            if (named) r.mcc$nameOnly(v);
            mcc$put(r, name, v);
            if (named) r.mcc$nameOnly(v); // registering it numbers it again
        }, r::mcc$dropName);
    }

    /** The bits as Forge had them: a bit set for each number in use. Where the registry numbers its entries itself they are a copy, and writing to them does nothing. */
    public static <V extends IForgeRegistryEntry<V>> java.util.BitSet mcc$get$availabilityMap(ForgeRegistry<V> r) {
        if (r.mcc$numberStore()) return r.mcc$taken();
        java.util.BitSet taken = new java.util.BitSet();
        for (int id : mcc$idTable(r).keySet()) taken.set(id);
        return taken;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V extends IForgeRegistryEntry<V>> com.google.common.collect.BiMap<Object, V> mcc$get$owners(ForgeRegistry<V> r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.<Object, V>biMap(() -> (com.google.common.collect.BiMap) mcc$nameTable(r),
                (owner, v) -> mcc$put(r, owner instanceof ResourceLocation name ? name : null, v),
                owner -> { if (owner instanceof ResourceLocation name) mcc$remove(r, name); });
    }

    public static <V extends IForgeRegistryEntry<V>> java.util.Map<ResourceLocation, ?> mcc$get$slaves(ForgeRegistry<V> r) {
        synchronized (IForgeRegistryInternal.SLAVE_MAPS) {
            return IForgeRegistryInternal.SLAVE_MAPS.computeIfAbsent(r, k -> new java.util.HashMap<>());
        }
    }

    public int getMaxId() {
        return getValues().size();
    }
}
