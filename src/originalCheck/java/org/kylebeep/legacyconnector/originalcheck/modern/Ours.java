package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Field;

/** Apart from {@link Start}: that class is also read beside the original, where 1.16.5 has none of these names and Java refuses a class that needs them. */
final class Ours {
    private Ours() {}

    /** The types of water, lava and no fluid: NeoForge registers them as a mod does, the original had them as attributes of the fluids. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void fluidTypes() throws ReflectiveOperationException {
        var types = net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES;
        var all = (net.minecraft.core.WritableRegistry) net.minecraft.core.registries.BuiltInRegistries.REGISTRY;
        ((net.minecraft.core.MappedRegistry) all).unfreeze();
        ((net.minecraft.core.MappedRegistry) types).unfreeze();
        if (!all.containsKey(types.key().location())) net.minecraft.core.Registry.register(all, types.key().location(), types);
        Field register = net.neoforged.neoforge.common.NeoForgeMod.class.getDeclaredField("VANILLA_FLUID_TYPES");
        register.setAccessible(true);
        Field entries = net.neoforged.neoforge.registries.DeferredRegister.class.getDeclaredField("entries");
        entries.setAccessible(true);
        for (var e : ((java.util.Map<net.neoforged.neoforge.registries.DeferredHolder<?, ?>, java.util.function.Supplier<?>>) entries.get(register.get(null))).entrySet()) {
            net.minecraft.core.Registry.register((net.minecraft.core.Registry) types, e.getKey().getId(), e.getValue().get());
        }
        types.freeze();
        all.freeze();
    }

    /** What a mod writes on the one empty stack stands beside it on our side; the next call finds it as it was at the start, as the original's. */
    static Runnable emptyStackForgets() throws ReflectiveOperationException {
        Field tags = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.class.getDeclaredField("EMPTY_TAGS");
        tags.setAccessible(true);
        return ((java.util.Map<?, ?>) tags.get(null))::clear;
    }
}
