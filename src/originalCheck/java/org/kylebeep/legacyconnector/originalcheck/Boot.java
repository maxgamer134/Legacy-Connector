package org.kylebeep.legacyconnector.originalcheck;

import java.util.List;
import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;

/** Starts the registries of both games: the original's by its own bootstrap, today's (which the shim's blocks and items stand on) as a unit test does. No world, no window. */
public final class Boot {
    private Boot() {}

    /** Today's game alone. */
    public static void today() throws Exception {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.DEDICATED_SERVER); // a client is asked for its render thread, which needs a window
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var numbers = net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY;
        if (numbers.size() == 0) {
            for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(numbers::add);
        }
    }

    static void both(Side original, String version) throws Exception {
        today();
        legacyMeta();
        loaderWithoutMods(original);
        // what the layer loads before the mods
        for (String c : new String[] {"Blocks", "Items", "MobEffects", "Enchantments"}) {
            try {
                Class.forName("legacyconnector.v" + version.replace('.', '_') + ".net.minecraft.init." + c);
            } catch (ClassNotFoundException e) {
                // 1.7.10 has the first two
            }
        }
        // the old bootstrap sends System.out to its log
        var out = System.out;
        var err = System.err;
        try {
            original.type("net.minecraft.init.Bootstrap").getMethod("register").invoke(null);
            // the graphics the layer answers for are fancy, the original starts with the fast leaves
            for (String leaves : new String[] {"LEAVES", "LEAVES2", "leaves", "leaves2"}) {
                try {
                    Object block = original.type("net.minecraft.init.Blocks").getField(leaves).get(null);
                    // the one method that takes a flag: setGraphicsLevel, func_150122_b in 1.7.10
                    for (Class<?> c = block.getClass(); c != original.type("net.minecraft.block.Block"); c = c.getSuperclass()) {
                        for (var m : c.getDeclaredMethods()) {
                            if (m.getReturnType() == void.class && m.getParameterCount() == 1 && m.getParameterTypes()[0] == boolean.class) m.invoke(block, true);
                        }
                    }
                } catch (NoSuchFieldException e) {
                    // the other version's name
                }
            }
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
    }

    /** Forge's registries ask its loader for the mod at work. Its constructor wants the launcher's class loader, so it is made without: a loader that found no mod. */
    private static void loaderWithoutMods(Side original) throws ReflectiveOperationException {
        for (String name : new String[] {"net.minecraftforge.fml.common.Loader", "cpw.mods.fml.common.Loader"}) {
            if (!original.has(name)) continue;
            Class<?> type = original.type(name);
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Object loader = ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
            for (var f : type.getDeclaredFields()) {
                f.setAccessible(true);
                boolean fixed = java.lang.reflect.Modifier.isStatic(f.getModifiers());
                if (fixed && f.getType() == type) f.set(null, loader);
                else if (!fixed && f.getType() == List.class) f.set(loader, new java.util.ArrayList<>());
                else if (!fixed && f.getType() == Map.class) f.set(loader, new java.util.HashMap<>());
            }
        }
    }

    /** The layer's data component for the damage of a 1.7.10 stack, which the mod registers in the game. */
    private static void legacyMeta() throws ReflectiveOperationException {
        var holder = org.kylebeep.legacyconnector.core.data.CompatComponents.LEGACY_META;
        var types = (net.minecraft.core.MappedRegistry<net.minecraft.core.component.DataComponentType<?>>) net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;
        types.unfreeze();
        net.minecraft.core.Registry.register(types, holder.getId(), net.minecraft.core.component.DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT)
                .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
        var bind = net.neoforged.neoforge.registries.DeferredHolder.class.getDeclaredMethod("bind", boolean.class);
        bind.setAccessible(true);
        bind.invoke(holder, false);
    }
}
