package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

/**
 * 1.19.2's {@code HolderSet.isValidInRegistry(Registry)} became {@code canSerializeIn(HolderOwner)} in 1.19.3. A mod's own holder set (Structure Gel's
 * filter set) keeps the old method; the 1.21.1 one (a bridge, {@code mc-bridges.tsv}) calls it with the registry that owner belongs to.
 */
public final class HolderSets1192 {
    private HolderSets1192() {}

    /** 1.19.2 {@code Holder.Reference.createStandAlone(registry, key)}: the holder is owned by the registry's holder owner since 1.19.3. */
    public static <T> Holder.Reference<T> createStandAlone(Registry<T> registry, ResourceKey<T> key) {
        return Holder.Reference.createStandAlone(registry.holderOwner(), key);
    }

    /**
     * 1.19.2 {@code holder.bind(key, value)}: a registry of the mod's own (Repurposed Structures' map registries) binds the holders it makes; 1.19.3
     * split it into the package-private {@code bindKey} and the protected {@code bindValue} (an access transformer cannot widen it: a Minecraft
     * subclass overrides it as protected), reached here by reflection. Without it the holders stayed unbound and the mod's own freeze check stopped
     * the server.
     */
    public static <T> void bind(Holder.Reference<T> holder, ResourceKey<T> key, T value) {
        try {
            BIND_KEY.invoke(holder, key);
            BIND_VALUE.invoke(holder, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    private static final java.lang.reflect.Method BIND_KEY = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Holder.Reference.class, "bindKey",
            ResourceKey.class);
    private static final java.lang.reflect.Method BIND_VALUE = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Holder.Reference.class,
            "bindValue", Object.class);

    /** 1.19.2 {@code Holder.Reference.createIntrusive(registry, value)}: the holder is owned by the registry's holder owner since 1.19.3. */
    public static <T> Holder.Reference<T> createIntrusive(Registry<T> registry, T value) {
        return Holder.Reference.createIntrusive(registry.holderOwner(), value);
    }

    /**
     * The registry whose holders {@code owner} owns: a built-in registry, a 1.19.2 world generation stand-in, or one of the running world's registries;
     * null when none is found (a holder set's check of 1.19.2 mostly answered without its registry).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Registry<?> registryOf(HolderOwner<?> owner) {
        if (owner == null) return null;
        for (Registry<?> r : BuiltInRegistries.REGISTRY) {
            if (r.holderOwner() == owner || (owner instanceof Registry<?> self && self == r)) return r;
        }
        try {
            for (Registry<?> r : BuiltinRegistries1192.standIns().values()) if (r.holderOwner() == owner) return r;
            net.minecraft.core.RegistryAccess world = BuiltinRegistries1192.worldAccess();
            if (world != null) {
                for (var e : (Iterable<net.minecraft.core.RegistryAccess.RegistryEntry<?>>) (Iterable) world.registries()::iterator) {
                    if (e.value().holderOwner() == owner) return e.value();
                }
            }
        } catch (RuntimeException ignored) {
            // no world registries yet
        }
        return null;
    }

    // --- ATM8 client gaps
    /**
     * A call of 1.19.2's {@code HolderSet.isValidInRegistry(registry)} (Spirit's recipe codec, while the recipe packet is written: the player
     * could not join, pack client run 34): 1.19.3's {@code canSerializeIn(registry.holderOwner())}. A null registry answers false.
     */
    public static <T> boolean isValidInRegistry(net.minecraft.core.HolderSet<T> set, Registry<T> registry) {
        return registry != null && set.canSerializeIn(registry.holderOwner());
    }

    /** As above for one holder: {@code Holder.isValidInRegistry(registry)}. */
    public static <T> boolean isValidInRegistry(Holder<T> holder, Registry<T> registry) {
        return registry != null && holder.canSerializeIn(registry.holderOwner());
    }
    // --- END ATM8 client gaps
}
