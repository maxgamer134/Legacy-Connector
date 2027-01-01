package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/** Apart from {@link Start}: that class is also read beside the original, where 1.16.5 has none of these names and Java refuses a class that needs them. */
final class Ours {
    private Ours() {}

    /**
     * NeoForge's own registries and what its own mod puts there when the game starts: the types of water, lava and no fluid (attributes of the fluids in the
     * original), conditions, ingredient types, biome and loot modifiers.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void registries() throws ReflectiveOperationException {
        var all = (net.minecraft.core.MappedRegistry) net.minecraft.core.registries.BuiltInRegistries.REGISTRY;
        Map<Object, net.minecraft.core.MappedRegistry> own = new HashMap<>();
        all.unfreeze();
        for (Field f : net.neoforged.neoforge.registries.NeoForgeRegistries.class.getFields()) {
            if (!(f.get(null) instanceof net.minecraft.core.MappedRegistry registry)) continue;
            own.put(registry.key(), registry);
            if (!all.containsKey(registry.key().location())) net.minecraft.core.Registry.register(all, registry.key().location(), registry);
        }
        Field entries = net.neoforged.neoforge.registries.DeferredRegister.class.getDeclaredField("entries");
        entries.setAccessible(true);
        for (Field f : net.neoforged.neoforge.common.NeoForgeMod.class.getDeclaredFields()) {
            if (f.getType() != net.neoforged.neoforge.registries.DeferredRegister.class) continue;
            f.setAccessible(true);
            var register = (net.neoforged.neoforge.registries.DeferredRegister<?>) f.get(null);
            var registry = own.get(register.getRegistryKey());
            if (registry == null) continue;
            registry.unfreeze();
            for (var e : ((Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, java.util.function.Supplier<?>>) entries.get(register)).entrySet()) {
                if (!registry.containsKey(e.getKey().getId())) net.minecraft.core.Registry.register((net.minecraft.core.Registry) registry, e.getKey().getId(), e.getValue().get());
            }
        }
        own.values().forEach(net.minecraft.core.MappedRegistry::freeze);
        all.freeze();
    }

    /** What a mod writes on the one empty stack stands beside it on our side; the next call finds it as it was at the start, as the original's. */
    static Runnable emptyStackForgets() throws ReflectiveOperationException {
        Field tags = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.class.getDeclaredField("EMPTY_TAGS");
        tags.setAccessible(true);
        return ((Map<?, ?>) tags.get(null))::clear;
    }
}
