package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.7.10 registered a fluid itself when a mod registered a container for it first. */
class ContainerRegistersFluid1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemStack stack(net.minecraft.world.item.Item item) {
        return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
    }

    @Test
    void aContainerBringsItsFluidAlong() {
        Fluid first = new Fluid("container_first"), second = new Fluid("container_second");
        assertFalse(FluidRegistry.isFluidRegistered(first));
        FluidContainerRegistry.registerFluidContainer(first, stack(Items.HONEY_BOTTLE), stack(Items.GLASS_BOTTLE));
        FluidContainerRegistry.registerFluidContainer(second, stack(Items.MUSHROOM_STEW));
        assertTrue(FluidRegistry.isFluidRegistered(first));
        assertTrue(FluidRegistry.isFluidRegistered(second));
    }
}
