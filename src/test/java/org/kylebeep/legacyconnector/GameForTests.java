package org.kylebeep.legacyconnector;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;

/** Starts the game's registries for a unit test. Without the list of mods the first test of a run fails, and with it every later one that needs a block. */
public final class GameForTests {
    private GameForTests() {}

    public static void boot() {
        try {
            var dist = FMLLoader.class.getDeclaredField("dist");
            dist.setAccessible(true);
            dist.set(null, Dist.CLIENT);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        folder();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // the layer's own components are there in every game: a test that needs them must not wait for another test to bind them
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindTradeRule();
        states();
    }

    /** A game folder of its own, unless the test named one: the game's option and log classes ask for it as soon as they load. */
    private static void folder() {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() != null) return;
        try {
            java.nio.file.Path folder = java.nio.file.Files.createTempDirectory("gamefortests");
            net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(folder);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Numbers the states of all blocks as the loader does when it closes the registries, which no unit test does; also after a test added single ones itself. */
    static void states() {
        var numbers = net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY;
        if (numbers.size() > 20000 && numbers.byId(0) == net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()) return;
        clearStates();
        for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(numbers::add);
    }

    static void clearStates() {
        var numbers = net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY;
        try {
            var clear = numbers.getClass().getDeclaredMethod("clear");
            clear.setAccessible(true);
            clear.invoke(numbers);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Gives NeoForge's own attributes a value, which every living entity asks for; for tests that construct a mob. */
    public static void living() {
        entities();
        try {
            var holder = net.neoforged.neoforge.registries.DeferredHolder.class.getDeclaredField("holder");
            holder.setAccessible(true);
            for (var attribute : List.of(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED, net.neoforged.neoforge.common.NeoForgeMod.NAMETAG_DISTANCE,
                    net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT)) {
                if (holder.get(attribute) == null) {
                    holder.set(attribute, net.minecraft.core.Holder.direct(new net.minecraft.world.entity.ai.attributes.RangedAttribute("test", 1.0D, 0.0D, 1024.0D)));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Gives the game's fluid types a value; every new entity asks for the empty one, a ticking one for water and lava: NeoForge registers it with its mod, which no unit test loads. */
    public static void entities() {
        boot();
        try {
            var holder = net.neoforged.neoforge.registries.DeferredHolder.class.getDeclaredField("holder");
            holder.setAccessible(true);
            for (var kind : java.util.List.of(net.neoforged.neoforge.common.NeoForgeMod.EMPTY_TYPE, net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE,
                    net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE)) {
                if (holder.get(kind) == null) holder.set(kind, net.minecraft.core.Holder.direct(new net.neoforged.neoforge.fluids.FluidType(net.neoforged.neoforge.fluids.FluidType.Properties.create())));
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
