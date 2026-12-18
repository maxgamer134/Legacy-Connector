package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylepitcock.legacyconnector.v1_18_2.Registry1182;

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

    /** {@code register.makeRegistry(type, builder)}. */
    @SuppressWarnings({"rawtypes"})
    public static Supplier makeRegistry(DeferredRegister register, Class<?> type, Supplier builder) {
        MADE.put(type, register.getRegistryKey());
        return legacyconnector.v1_20_1.ForgeApi1201.makeRegistry(register, builder);
    }

    /** {@code DeferredRegister.create(type, modid)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static DeferredRegister create(Class<?> type, String modid) {
        ResourceKey key = keyOf(type);
        if (key == null) key = built(type);
        if (key == null) {
            // Forge 36/37: the register of a mod's own registry, named later by makeRegistry(name, builder) ({@link #makeRegistry(DeferredRegister, String,
            // Supplier)}); until then it holds its entries under a provisional registry key, which that call replaces
            DeferredRegister register = DeferredRegister.create(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    "legacyconnector", "unnamed/" + modid + "/" + type.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_"))), modid);
            UNNAMED.put(register, type);
            return register;
        }
        return DeferredRegister.create(key, modid);
    }

    /**
     * Forge 36/37's {@code register.makeRegistry(name, builder)}: the registry {@code modid:name}, made from the builder. A register asked for by entry
     * class before ({@code create(Thing.class, modid)}, the registry not known yet) takes that name now: its key and the keys of the holders it already
     * gave out are moved to {@code modid:name} (they are bound only when the registry fires its events), and the class finds the registry from now on.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Supplier makeRegistry(DeferredRegister register, String name, Supplier builder) {
        ResourceKey key = ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(register.getNamespace(), name));
        Class<?> type = UNNAMED.remove(register);
        if (!register.getRegistryKey().equals(key)) rename(register, key);
        if (type != null) MADE.put(type, key);
        return legacyconnector.v1_20_1.ForgeApi1201.makeRegistry(register, builder);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void rename(DeferredRegister register, ResourceKey key) {
        try {
            java.lang.reflect.Field registryKey = DeferredRegister.class.getDeclaredField("registryKey");
            java.lang.reflect.Field entries = DeferredRegister.class.getDeclaredField("entries");
            java.lang.reflect.Field registryHolder = DeferredRegister.class.getDeclaredField("registryHolder");
            java.lang.reflect.Field holderKey = net.neoforged.neoforge.registries.DeferredHolder.class.getDeclaredField("key");
            registryKey.setAccessible(true);
            entries.setAccessible(true);
            registryHolder.setAccessible(true);
            holderKey.setAccessible(true);
            registryKey.set(register, key);
            registryHolder.set(register, null);
            Map map = (Map) entries.get(register);
            // the holders hash by their key: the map is filled again after the keys change (its view, getEntries(), stays the same object)
            java.util.LinkedHashMap copy = new java.util.LinkedHashMap(map);
            map.clear();
            for (Object o : copy.entrySet()) {
                Map.Entry e = (Map.Entry) o;
                ResourceKey old = (ResourceKey) holderKey.get(e.getKey());
                holderKey.set(e.getKey(), ResourceKey.create(key, old.location()));
                map.put(e.getKey(), e.getValue());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Legacy Connector: cannot name the registry of deferred register " + register.getRegistryKey().location() + " " + key.location(), e);
        }
    }

    /** {@code RegistryObject.of(name, type, modid)} (also {@code ofOptional}): the holder of {@code name} in the registry of entries {@code type}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.registries.DeferredHolder holder(net.minecraft.resources.ResourceLocation name, Class<?> type, String modid) {
        ResourceKey key = keyOf(type);
        if (key == null) key = built(type);
        if (key == null) throw new IllegalStateException("Legacy Connector: no registry for entries of " + type.getName() + " (RegistryObject.of of Forge 1.18.2)");
        return net.neoforged.neoforge.registries.DeferredHolder.create(key, name);
    }

    /** Minecraft 1.18.2's {@code Registry.registerSimple(key, lifecycle, bootstrap)} (private; mods reach it through invoker mixins): 1.19.2's form, which had no lifecycle. */
    public static <T> net.minecraft.core.Registry<T> registerSimple(ResourceKey<? extends net.minecraft.core.Registry<T>> key, com.mojang.serialization.Lifecycle lifecycle,
            org.kylepitcock.legacyconnector.v1_19_2.migrate.RegistryBootstrap1192<T> bootstrap) {
        return org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerSimple(key, bootstrap);
    }

    /** Forge 1.18.2's {@code RegistryManager.getRegistry(Class)}: the registry of that entry class, or null when there is none (as Forge answered). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry managerRegistry(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, Class<?> type) {
        ResourceKey key = keyOf(type);
        return key == null ? null : manager.getRegistry(key);
    }

    /**
     * Forge 1.18.2's {@code RegistryManager.getRegistry(ResourceLocation)}: null for a vanilla registry Forge 40 had no Forge registry for (trunk
     * placer types, worldgen data, ...), as Forge answered. Libraries choose their path by it: Architectury files such an entry for the vanilla
     * registry (registered during the block event) and a Forge-backed one for a {@code RegistryEvent.Register} of that type, which 1.18.2 never posted,
     * so the entry never got registered.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry managerRegistryByName(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, net.minecraft.resources.ResourceLocation name) {
        return hadForgeRegistry(name) ? manager.getRegistry(name) : null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry managerRegistryByKey(
            legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager manager, ResourceKey key) {
        return key == null ? null : managerRegistryByName(manager, key.location());
    }

    /** Whether Forge 40 had a Forge registry under {@code name}: a {@code minecraft} registry only when its 1.18.2 event was typed; a mod's own always. */
    static boolean hadForgeRegistry(net.minecraft.resources.ResourceLocation name) {
        if (name == null) return false;
        if (!name.getNamespace().equals("minecraft")) return true;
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
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            ResourceKey<? extends Registry<?>> key = b.get(c.getName());
            if (key != null) return key;
        }
        return null;
    }

    private static Map<String, ResourceKey<? extends Registry<?>>> readBuilt() {
        Map<String, ResourceKey<? extends Registry<?>>> out = new ConcurrentHashMap<>();
        for (net.neoforged.neoforgespi.language.IModFileInfo info : net.neoforged.fml.ModList.get().getModFiles()) {
            java.nio.file.Path p = info.getFile().findResource("META-INF", "legacyconnector", "registry-types-1182.tsv");
            if (!java.nio.file.Files.isRegularFile(p)) continue;
            try {
                for (String line : java.nio.file.Files.readAllLines(p)) {
                    String[] f = line.split("\t");
                    if (f.length == 2) out.putIfAbsent(f[0], ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.parse(f[1])));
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
