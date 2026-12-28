package org.kylebeep.legacyconnector.v1_19_2.migrate;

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
        return Holder.Reference.createStandAlone(registry, key);
    }

    /**
     * 1.19.2 {@code new HolderSet.Named(registry, tag)}: an unbound named set, the usual fallback for a tag the registry does not have
     * ({@code registry.getTag(tag).orElse(new Named(registry, tag))}, empty until bound). Its owner is the registry's holder owner since 1.19.3, and the
     * constructor is package-private there (opened by the layer's access transformer).
     */
    public static <T> net.minecraft.core.HolderSet.Named<T> named(Registry<T> registry, net.minecraft.tags.TagKey<T> tag) {
        return new net.minecraft.core.HolderSet.Named<>(registry, tag);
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

    /** 1.19.2 {@code holder.getType()}: whether the holder is a stand-alone one or the intrusive one of a built object (a private field since 1.19.3). */
    public static Holder.Reference.Type referenceType(Holder.Reference<?> holder) {
        try {
            return (Holder.Reference.Type) TYPE.get(holder);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final java.lang.reflect.Field TYPE = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(Holder.Reference.class, "type");

    private static final java.lang.reflect.Method BIND_KEY = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Holder.Reference.class, "bindKey",
            ResourceKey.class);
    private static final java.lang.reflect.Method BIND_VALUE = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Holder.Reference.class,
            "bindValue", Object.class);

    /** 1.19.2 {@code Holder.Reference.createIntrusive(registry, value)}: the holder is owned by the registry's holder owner since 1.19.3. */
    public static <T> Holder.Reference<T> createIntrusive(Registry<T> registry, T value) {
        return Holder.Reference.createIntrusive(registry, value);
    }

    /**
     * The registry whose holders {@code owner} owns: a built-in registry, a 1.19.2 world generation stand-in, or one of the running world's registries;
     * null when none is found (a holder set's check of 1.19.2 mostly answered without its registry).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Registry<?> registryOf(HolderOwner<?> owner) {
        if (owner == null) return null;
        for (Registry<?> r : BuiltInRegistries.REGISTRY) {
            if (r == owner || (owner instanceof Registry<?> self && self == r)) return r;
        }
        try {
            for (Registry<?> r : BuiltinRegistries1192.standIns().values()) if (r == owner) return r;
            net.minecraft.core.RegistryAccess world = BuiltinRegistries1192.worldAccess();
            if (world != null) {
                for (var e : (Iterable<net.minecraft.core.RegistryAccess.RegistryEntry<?>>) (Iterable) world.registries()::iterator) {
                    if (e.value() == owner) return e.value();
                }
            }
            // what mods registered in code, written as data again while a world is open (the connection's packs): a mod's own holder (Mythic Botany's)
            // was not valid there, and its biomes were reported as left out
            return BuiltinRegistries1192.registeredWith(owner);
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
        return registry != null && set.canSerializeIn(registry);
    }

    /** As above for one holder: {@code Holder.isValidInRegistry(registry)}. */
    public static <T> boolean isValidInRegistry(Holder<T> holder, Registry<T> registry) {
        return registry != null && holder.canSerializeIn(registry);
    }
    // --- END ATM8 client gaps
}
