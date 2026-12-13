package org.kylepitcock.legacyconnector.compat;

import org.kylepitcock.legacyconnector.compat.tinkers.FoundryClientApi1122;
import org.kylepitcock.legacyconnector.compat.tinkers.FoundryFluids1122;
import org.kylepitcock.legacyconnector.compat.tinkers.FoundryMaterials1122;

/** Registration points for narrowly scoped 1.12.2 native-mod adapters. */
public final class Compat1122 {
    private Compat1122() {}

    public static void register() {
        FoundryMaterials1122.register();
        org.kylepitcock.legacyconnector.compat.invtweaks.InvTweaksContainers.register(); // members its coremod adds to vanilla containers
        org.kylepitcock.legacyconnector.compat.endercore.EnderCoreElytra1122.register();
        // Fluidlogged API bridge: the held-fluid store for blocks without a waterlogged state (doors), both sides; only when the library is bridged
        org.kylepitcock.legacyconnector.v1_12_2.compat.fluidlogged.FluidloggedBridge1122.install();
        // Fluidlogged API bridge: waterlogged states of hosted fluidloggable blocks draw their dry models (client only)
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.v1_12_2.compat.fluidlogged.client.FluidloggableModels1122.register();
    }

    public static void beforePreInit() {
        FoundryFluids1122.bind();
        org.kylepitcock.legacyconnector.compat.tinkers.Tinkers1122On1710.createFluidHolders();
        FoundryClientApi1122.initialize();
    }

    /** Generated server data of the native-mod adapters (recipes and tags from the API libraries' add-on registrations). */
    public static void data(java.util.Map<String, java.util.function.Supplier<byte[]>> out) {
        org.kylepitcock.legacyconnector.compat.farmersdelight.FarmersDelightNative1122.data(out);
    }

    /** After every legacy postInit, before the 1.12.2 fluids get modern fluids. */
    public static void beforeFluids() {
        org.kylepitcock.legacyconnector.compat.tinkers.Tinkers1122On1710.bindFluidHolders();
    }

    /** After the 1.12.2 fluids got modern fluids (the end of the 1.12.2 afterPostInit). */
    public static void afterFluids() {
        org.kylepitcock.legacyconnector.compat.tinkers.Tinkers1122On1710.copyRegistrations();
        org.kylepitcock.legacyconnector.compat.tinkers.TinkersSmelteryMerge.apply(); // 1.7.10 smeltery recipes into the 1.12.2 smeltery
        org.kylepitcock.legacyconnector.compat.enderio.EnderIOMachineMerge.apply(); // 1.7.10 machine recipes into the 1.12.2 machines
        org.kylepitcock.legacyconnector.compat.thaumcraft.Tc4Tc6Research.apply(); // both Thaumonomicons show both versions' research, one research
    }
}
