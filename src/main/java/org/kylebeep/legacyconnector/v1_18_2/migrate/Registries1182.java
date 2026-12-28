package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.v1_18_2.Registry1182;

/**
 * Forge 1.18.2 found registries by the class of their entries: {@code DeferredRegister.create(Block.class, modid)}, and a mod's own registry was made with
 * {@code makeRegistry(Thing.class, builder)}. Forge 41 dropped the class. The layer keeps the class of each registry a 1.18.2 mod makes and answers
 * {@code create(Class, modid)} with the register of the registry for that class (Minecraft's from the layer's table, mods' from {@link #makeRegistry}).
 */
public final class Registries1182 {
    private static final Map<Class<?>, ResourceKey<? extends Registry<?>>> MADE = new ConcurrentHashMap<>();
    /** Registers asked for by an entry class no registry is known for yet (Forge 36/37: named later by {@code makeRegistry(name, builder)}). */
    private static final Map<DeferredRegister<?>, Class<?>> UNNAMED = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    private Registries1182() {}

    /**
     * {@code register.makeRegistry(type, builder)}. Forge 40 posted {@code RegistryEvent.Register<type>} for such a registry like for any other, and mods
     * fill it there (the owner registers the registry's default entry, other mods their own entries), so the registry is typed for
     * the legacy event ({@code Registry1182.modRegistry}). Before, the event never came: the registries had no default entry and every lookup of an
     * unknown name failed ("this.defaultValue is null").
     */
    @SuppressWarnings({"rawtypes"})
    public static Supplier makeRegistry(DeferredRegister register, Class<?> type, Supplier builder) {
        named(type, register.getRegistryKey());
        org.kylebeep.legacyconnector.v1_18_2.Registry1182.modRegistry(register.getRegistryKey(), type);
        return legacyconnector.v1_20_1.ForgeApi1201.makeRegistry(register, builder);
    }

    /**
     * The registry for {@code type} now has a name (a mod made it with {@code RegistryBuilder.setType(type)} in the NewRegistry event): every register
     * asked for by that class before (another mod's {@code create(Type.class, modid)} while it constructed) moves to it, as {@link #makeRegistry} moves
     * the registry owner's own. Before, such a register kept its provisional key and its entries never reached the registry. Holders asked for
     * by that class or a sub class ({@link #holder}, {@code RegistryObject.of(name, type, modid)}) take the key too.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void named(Class<?> type, ResourceKey<? extends Registry<?>> key) {
        if (type == null || key == null) return;
        List<DeferredRegister> waiting = new ArrayList<>();
        synchronized (UNNAMED) {
            for (var it = UNNAMED.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                if (!e.getValue().equals(type)) continue;
                waiting.add(e.getKey());
                it.remove();
            }
        }
        for (DeferredRegister register : waiting) {
            if (!register.getRegistryKey().equals(key)) rename(register, (ResourceKey) key);
        }
        MADE.putIfAbsent(type, key);
        // holders RegistryObject.of(name, type, modid) gave out for this class (or a subclass) before take the key too
        for (Map.Entry<Class<?>, java.util.List<net.neoforged.neoforge.registries.DeferredHolder<?, ?>>> e : WAITING.entrySet()) {
            if (!type.isAssignableFrom(e.getKey())) continue;
            if (!WAITING.remove(e.getKey(), e.getValue())) continue;
            synchronized (e.getValue()) {
                for (net.neoforged.neoforge.registries.DeferredHolder<?, ?> h : e.getValue()) rekey(h, key);
            }
        }
    }

    /** {@code DeferredRegister.create(type, modid)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister create(Class<?> type, String modid) {
        ResourceKey key = keyOf(type);
        if (key == null) key = built(type);
        if (key == null) return provisional(type, modid);
        return DeferredRegister.create(key, modid);
    }

    /**
     * Forge 36/37: the register of a registry not named yet, by the mod's own makeRegistry(name, builder) ({@link #makeRegistry(DeferredRegister, String,
     * Supplier)}) or another mod's RegistryBuilder ({@link #named}); until then it holds its entries under a provisional registry key, which that replaces.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static DeferredRegister provisional(Class<?> type, String modid) {
        DeferredRegister register = DeferredRegister.create(ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.fromNamespaceAndPath(
                "legacyconnector", "unnamed/" + modid + "/" + type.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_"))), modid);
        UNNAMED.put(register, type);
        return register;
    }

    /**
     * Forge 36/37's {@code register.makeRegistry(name, builder)}: the registry {@code modid:name}, made from the builder. A register asked for by entry
     * class before ({@code create(Thing.class, modid)}, the registry not known yet) takes that name now: its key and the keys of the holders it already
     * gave out are moved to {@code modid:name} (they are bound only when the registry fires its events), and the class finds the registry from now on.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Supplier makeRegistry(DeferredRegister register, String name, Supplier builder) {
        ResourceKey key = ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.fromNamespaceAndPath(register.getNamespace(), name));
        Class<?> type = UNNAMED.remove(register);
        if (!register.getRegistryKey().equals(key)) rename(register, key);
        if (type != null) {
            named(type, key);
            // typed for the legacy event, as makeRegistry(type, builder) is: mods fill such a registry in their RegistryEvent.Register<type> handler
            // (the owner registers the empty default entry there). Without it the event never came and the default entry was missing.
            org.kylebeep.legacyconnector.v1_18_2.Registry1182.modRegistry(key, type);
        }
        return legacyconnector.v1_20_1.ForgeApi1201.makeRegistry(register, builder);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void rename(DeferredRegister register, ResourceKey key) {
        try {
            java.lang.reflect.Field registryKey = DeferredRegister.class.getDeclaredField("registryKey");
            java.lang.reflect.Field entries = DeferredRegister.class.getDeclaredField("entries");
            java.lang.reflect.Field registryHolder = DeferredRegister.class.getDeclaredField("registryHolder");
            java.lang.reflect.Field holderKey = holderKeyField();
            registryKey.setAccessible(true);
            entries.setAccessible(true);
            registryHolder.setAccessible(true);
            registryKey.set(register, key);
            registryHolder.set(register, null);
            Map map = (Map) entries.get(register);
            // the holders hash by their key: the map is filled again after the keys change (its view, getEntries(), stays the same object)
            java.util.LinkedHashMap copy = new java.util.LinkedHashMap(map);
            map.clear();
            for (Object o : copy.entrySet()) {
                Map.Entry e = (Map.Entry) o;
                ResourceKey old = (ResourceKey) holderKey.get(e.getKey());
                holderKey.set(e.getKey(), ResourceKey.create(key, old.identifier()));
                map.put(e.getKey(), e.getValue());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Legacy Connector: cannot name the registry of deferred register " + register.getRegistryKey().identifier() + " " + key.identifier(), e);
        }
    }

    private static java.lang.reflect.Field holderKeyField() throws NoSuchFieldException {
        java.lang.reflect.Field f = net.neoforged.neoforge.registries.DeferredHolder.class.getDeclaredField("key");
        f.setAccessible(true);
        return f;
    }

    /**
     * Holders asked for by entry class before any registry of that class was named ({@link #holder}), by that class. Forge 36/37 looked the registry
     * of a {@code RegistryObject.of(name, type, modid)} up when the object holders were applied, not when the call was made; such a holder waits under
     * a provisional key and takes the registry's key when a registry for the class (or a super class) is named ({@link #named}).
     */
    private static final Map<Class<?>, java.util.List<net.neoforged.neoforge.registries.DeferredHolder<?, ?>>> WAITING = new ConcurrentHashMap<>();

    private static void rekey(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder, ResourceKey<? extends Registry<?>> registry) {
        try {
            java.lang.reflect.Field holderKey = holderKeyField();
            ResourceKey<?> old = (ResourceKey<?>) holderKey.get(holder);
            holderKey.set(holder, ResourceKey.create((ResourceKey) registry, old.identifier()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Legacy Connector: cannot move holder " + holder.getId() + " into registry " + registry.identifier(), e);
        }
    }

    /** The provisional registry key of holders waiting for the registry of {@code type}. */
    static ResourceKey<? extends Registry<?>> waitingKey(Class<?> type) {
        return ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector",
                "unnamed/" + type.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_")));
    }

    /**
     * {@code RegistryObject.of(name, type, modid)} (also {@code ofOptional}): the holder of {@code name} in the registry of entries {@code type}. When
     * no registry for that class is known yet (a mod's own registry named later), the holder waits for it ({@link #WAITING}); it binds once named.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.registries.DeferredHolder holder(net.minecraft.resources.Identifier name, Class<?> type, String modid) {
        ResourceKey key = keyOf(type);
        if (key == null) key = built(type);
        if (key != null) return net.neoforged.neoforge.registries.DeferredHolder.create(key, name);
        synchronized (WAITING) {
            key = keyOf(type); // named meanwhile
            if (key != null) return net.neoforged.neoforge.registries.DeferredHolder.create(key, name);
            net.neoforged.neoforge.registries.DeferredHolder h = net.neoforged.neoforge.registries.DeferredHolder.create((ResourceKey) waitingKey(type), name);
            WAITING.computeIfAbsent(type, t -> java.util.Collections.synchronizedList(new java.util.ArrayList<>())).add(h);
            return h;
        }
    }

    /**
     * Moves a holder made under a provisional key into the registry of entries {@code type}, or lets it wait for that registry as {@link #holder}
     * does ({@code RegistryObject.of(name, Supplier<Class>)}, whose class is known only when the holder is first resolved).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void place(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder, Class<?> type) {
        ResourceKey key = keyOf(type);
        if (key == null) key = built(type);
        if (key != null) {
            rekey(holder, key);
            return;
        }
        synchronized (WAITING) {
            key = keyOf(type); // named meanwhile
            if (key != null) {
                rekey(holder, key);
                return;
            }
            rekey(holder, waitingKey(type));
            WAITING.computeIfAbsent(type, t -> java.util.Collections.synchronizedList(new java.util.ArrayList<>())).add(holder);
        }
    }

    /** Minecraft 1.18.2's {@code Registry.registerSimple(key, lifecycle, bootstrap)} (private; mods reach it through invoker mixins): 1.19.2's form, which had no lifecycle. */
    public static <T> net.minecraft.core.Registry<T> registerSimple(ResourceKey<? extends net.minecraft.core.Registry<T>> key, com.mojang.serialization.Lifecycle lifecycle,
            org.kylebeep.legacyconnector.v1_19_2.migrate.RegistryBootstrap1192<T> bootstrap) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerSimple(key, bootstrap);
    }

    /** Forge 1.18.2's {@code RegistryManager.getRegistry(Class)}: the registry of that entry class, or null when there is none (as Forge answered). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry managerRegistry(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, Class<?> type) {
        ResourceKey key = keyOf(type);
        return key == null ? null : managerRegistryByName(manager, key.identifier());
    }

    /**
     * Forge 1.18.2's {@code RegistryManager.getRegistry(ResourceLocation)}: null for a vanilla registry Forge 40 had no Forge registry for (trunk
     * placer types, worldgen data, ...), as Forge answered. Libraries choose their path by it: Architectury files such an entry for the vanilla
     * registry (registered during the block event) and a Forge-backed one for a {@code RegistryEvent.Register} of that type, which 1.18.2 never posted,
     * so the entry never got registered.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry managerRegistryByName(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, net.minecraft.resources.Identifier name) {
        // the types whose registry had a default only until Forge 40: the handle ForgeRegistries.POI_TYPES answers these jars
        if (net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE.identifier().equals(name)) {
            return (legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry) PoiTypes1182.forgeRegistry();
        }
        return hadForgeRegistry(name) ? manager.getRegistry(name) : null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry managerRegistryByKey(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, ResourceKey key) {
        return key == null ? null : managerRegistryByName(manager, key.identifier());
    }

    /** Whether Forge 40 had a Forge registry under {@code name}: a {@code minecraft} registry only when its 1.18.2 event was typed; a mod's own always. */
    static boolean hadForgeRegistry(net.minecraft.resources.Identifier name) {
        if (name == null) return false;
        if (!name.getNamespace().equals("minecraft")) return true;
        // enchantments: a Forge registry in 1.18.2, data-driven in 1.21.1; RegistryManager answers the legacy registry ForgeRegistries.ENCHANTMENTS reads
        // (JEI wraps it by the vanilla key and lists every enchantment for its anvil recipes)
        if (name.getPath().equals("enchantment")) return true;
        return Registry1182.typeOf(ResourceKey.createRegistryKey(name)) != null;
    }

    private static volatile Map<String, ResourceKey<? extends Registry<?>>> built;

    /**
     * The registry a jar builds for entries of {@code type} (or a super class), as the loader read it from the jar's {@code RegistryBuilder} chain
     * ({@code META-INF/legacyconnector/registry-types-1182.tsv}): Forge 1.18.2 let a mod ask for the register before the registry existed.
     */
    static ResourceKey<? extends Registry<?>> built(Class<?> type) {
        Map<String, ResourceKey<? extends Registry<?>>> b = built;
        if (b == null) {
            synchronized (Registries1182.class) {
                if (built == null) built = readBuilt();
                b = built;
            }
            if (b == null) return null; // no mod list yet: asked again later
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            ResourceKey<? extends Registry<?>> key = b.get(c.getName());
            if (key != null) return key;
        }
        return null;
    }

    private static Map<String, ResourceKey<? extends Registry<?>>> readBuilt() {
        net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
        if (mods == null) return null;
        Map<String, ResourceKey<? extends Registry<?>>> out = new ConcurrentHashMap<>();
        for (net.neoforged.neoforgespi.language.IModFileInfo info : mods.getModFiles()) {
            java.nio.file.Path p = info.getFile().findResource("META-INF", "legacyconnector", "registry-types-1182.tsv");
            if (!java.nio.file.Files.isRegularFile(p)) continue;
            try {
                for (String line : java.nio.file.Files.readAllLines(p)) {
                    String[] f = line.split("\t");
                    if (f.length == 2) out.putIfAbsent(f[0], ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.parse(f[1])));
                }
            } catch (java.io.IOException | RuntimeException e) {
                // a damaged table only loses its answers
            }
        }
        return out;
    }

    /** The registry whose entries are {@code type}: exactly that class first, then the closest registered super class. */
    static ResourceKey<? extends Registry<?>> keyOf(Class<?> type) {
        ResourceKey<? extends Registry<?>> made = MADE.get(type);
        if (made != null) return made;
        ResourceKey<? extends Registry<?>> known = Registry1182.keyOf(type);
        if (known != null) return known;
        for (Class<?> c = type.getSuperclass(); c != null && c != Object.class; c = c.getSuperclass()) {
            made = MADE.get(c);
            if (made != null) return made;
            known = Registry1182.keyOf(c);
            if (known != null) return known;
        }
        return null;
    }
}
