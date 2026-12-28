package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Forge 1.18.2 / 1.19.2 deferred register on a built-in world generation registry ({@code DeferredRegister.create(Registry.STRUCTURE_SET_REGISTRY,
 * modid)}, placed features, configured features, biomes...). Those registries were built in code then and took entries like any other; since 1.19.3
 * they are data, and NeoForge fires no {@code RegisterEvent} for them, so the entries would never be made and every holder would stay empty. Here the
 * entry goes into the built-in registry stand-in ({@link BuiltinRegistries1192}, which turns it into a file of the layer's data pack): when the mod first
 * asks its holder for the value (a mod's static initializer often does, as on Forge, where the holder of a vanilla registry existed at once), else after
 * every mod's registration ran (common setup), as Forge filled the register in its registry event.
 */
public final class DataRegisters1192 {
    private DataRegisters1192() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.19.2");
    private static final List<DataHolder<?, ?>> PENDING = new ArrayList<>();
    /** The pending entries by key, for a lookup of the stand-in that asks for one before anything read its holder ({@link #makePending}). */
    private static final java.util.Map<ResourceKey<?>, DataHolder<?, ?>> BY_KEY = new java.util.HashMap<>();

    /** The entries of each register that takes the path below: the register itself never hears of them. */
    private static final java.util.Map<DeferredRegister<?>, List<DeferredHolder<?, ?>>> ENTRIES = new java.util.IdentityHashMap<>();

    /** {@code register.getEntries()} of a 1.18.2 / 1.19.2 jar: a mod picks its random biome, or adds its biomes' dictionary types, by walking them. */
    public static java.util.Collection<?> entries(DeferredRegister<?> register) {
        synchronized (PENDING) {
            List<DeferredHolder<?, ?>> data = ENTRIES.get(register);
            return data != null ? java.util.Collections.unmodifiableList(data) : register.getEntries();
        }
    }

    /** {@code register.register(name, supplier)} of a 1.18.2 / 1.19.2 jar. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredHolder register(DeferredRegister register, String name, Supplier supplier) {
        ResourceKey<? extends Registry<?>> registryKey = register.getRegistryKey();
        if (!BuiltinRegistries1192.isStandInKey(registryKey) && !forgeDataRegistry(registryKey)) {
            return legacyconnector.v1_20_1.ForgeApi1201.drRegister(register, name, supplier);
        }
        ResourceKey key = ResourceKey.create((ResourceKey) registryKey, Identifier.fromNamespaceAndPath(register.getNamespace(), name));
        DataHolder holder = new DataHolder(key, supplier);
        synchronized (PENDING) {
            PENDING.add(holder);
            ENTRIES.computeIfAbsent(register, r -> new ArrayList<>()).add(holder);
            BY_KEY.putIfAbsent(key, holder);
        }
        return holder;
    }

    /**
     * Forge 1.19.2's own data pack registries (biome and structure modifiers): a deferred register on them gave built-in entries, which Forge copied
     * into each world's registry ({@code DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIERS, modid)}, a mod's ore biome modifiers). NeoForge
     * fires no {@code RegisterEvent} for a data pack registry, so the entries become files of the layer's data pack instead
     * ({@link WorldgenData1192#other}).
     */
    static boolean forgeDataRegistry(ResourceKey<?> key) {
        return key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS)
                || key.equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS);
    }

    /** Makes the entries no mod asked for yet (common setup: every mod's registration has run). */
    public static void install(IEventBus layerBus) {
        layerBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> flush());
    }

    /**
     * Makes every pending entry, one registry at a time in the order of 1.19.2's registry events ({@link BuiltinRegistries1192#order}: configured
     * features before the placed features that carry them, those before the biomes), each registry's entries in their registration order. A mod
     * whose class registers its biomes before its features (the biome deferred register first in the static initializer) had them made in that
     * order on Forge too, since each register was filled at its own registry's event; made in plain registration order, the biome read its placed
     * features before any existed. A supplier still reads another entry by key or holder at any time, which makes that one first.
     */
    static void flush() {
        List<DataHolder<?, ?>> all;
        synchronized (PENDING) {
            all = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        all.sort(java.util.Comparator.comparingInt(h -> BuiltinRegistries1192.order(h.getKey().registryKey())));
        // the keys stay known while the entries are made: a supplier that looks another pending entry up by key makes it on the spot
        for (DataHolder<?, ?> h : all) h.resolve(true);
        synchronized (PENDING) {
            for (DataHolder<?, ?> h : all) BY_KEY.remove(h.getKey(), h);
        }
    }

    /**
     * Makes the pending entry of {@code key}, if a deferred register holds one: the stand-in registry was asked for it by key (a mod reads its own placed
     * feature while it builds a biome, at the biome event). An entry whose supplier reads something not registered yet stays pending. False when no
     * deferred register holds the key or the entry could not be made.
     */
    static boolean makePending(ResourceKey<?> key) {
        DataHolder<?, ?> holder;
        synchronized (PENDING) {
            holder = BY_KEY.get(key);
        }
        return holder != null && holder.resolve() != null;
    }

    /** Test hook: forgets the pending entries. */
    static void reset() {
        synchronized (PENDING) {
            PENDING.clear();
            BY_KEY.clear();
            ENTRIES.clear();
        }
    }

    /** The holder of an entry made into the stand-in registry. */
    static final class DataHolder<R, T extends R> extends DeferredHolder<R, T> {
        private final Supplier<? extends T> supplier;
        private volatile Holder<R> made;
        private boolean failed;
        /** The supplier runs: a read of this same entry from inside it (through the stand-in's lookup) finds it not made yet instead of recursing. */
        private boolean making;

        DataHolder(ResourceKey<R> key, Supplier<? extends T> supplier) {
            super(key);
            this.supplier = supplier;
        }

        synchronized Holder<R> resolve() {
            return resolve(false);
        }

        /**
         * Makes the entry. A supplier that reads something not registered yet (the mod's own structure type, bound in its RegisterEvent) leaves the
         * entry pending until common setup ({@code last}), as Forge ran the supplier in the registry event, after the mod's other registers.
         */
        @SuppressWarnings("unchecked")
        synchronized Holder<R> resolve(boolean last) {
            if (made != null || failed || making) return made;
            making = true;
            try {
                T value = supplier.get();
                if (value == null) throw new NullPointerException("the supplier returned null");
                if (BuiltinRegistries1192.isStandInKey(key.registryKey())) {
                    Registry<R> standIn = BuiltinRegistries1192.standIn(key.registryKey());
                    made = BuiltinRegistries1192.register(standIn, key, (R) value);
                } else {
                    // a data pack registry without a stand-in (biome modifiers): a file of the layer's data pack; the code keeps the object
                    WorldgenData1192.other(key.registryKey(), key.identifier(), value);
                    made = Holder.direct((R) value);
                }
            } catch (RuntimeException | LinkageError e) {
                if (!last && notYet(e)) {
                    LOG.debug("Legacy Connector: the {} entry {} waits for common setup: {}", key.registry(), key.identifier(), e.toString());
                    return null;
                }
                failed = true;
                LOG.warn("Legacy Connector: the {} entry {} could not be made: {}", key.registry(), key.identifier(), e.toString());
            } finally {
                making = false;
            }
            return made;
        }

        /** Whether the failure is a read of something registered later (an unbound deferred holder, a registry object not present yet). */
        private static boolean notYet(Throwable e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                String m = String.valueOf(t.getMessage());
                if (m.contains("unbound value") || m.contains("not present") || m.contains("not bound") || m.contains("not made yet")) return true;
                if (t.getCause() == t) break;
            }
            return false;
        }

        /** Pending entries count as bound: their holder is this one, which makes the entry on its first read. */
        @Override
        public boolean isBound() {
            return resolve() != null || !failed;
        }

        /** A pending entry is written by its key (it will be in the registry the reference is read from). */
        @Override
        public boolean canSerializeIn(net.minecraft.core.HolderOwner<R> owner) {
            Holder<R> h = resolve();
            return h == null || h.canSerializeIn(owner);
        }

        @Override
        public Holder<R> getDelegate() {
            Holder<R> h = resolve();
            if (h != null) return h;
            if (!failed) return this;
            throw new IllegalStateException("Legacy Connector: " + key.registry() + " entry " + key.identifier() + " was not made");
        }

        @Override
        @SuppressWarnings("unchecked")
        public T value() {
            Holder<R> h = resolve();
            if (h == null) throw new IllegalStateException("Legacy Connector: " + key.registry() + " entry " + key.identifier() + " is not made yet");
            return (T) h.value();
        }

        @Override
        public T get() {
            return value();
        }
    }
}
