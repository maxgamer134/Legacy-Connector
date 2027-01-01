package org.kylebeep.legacyconnector.compat;

import org.kylebeep.legacyconnector.compat.tinkers.FoundryClientApi1122;
import org.kylebeep.legacyconnector.compat.tinkers.FoundryFluids1122;
import org.kylebeep.legacyconnector.compat.tinkers.FoundryTinkers1122;

/** Registration points for narrowly scoped 1.12.2 native-mod adapters. */
public final class Compat1122 {
    private Compat1122() {}

    public static void register() {
        FoundryTinkers1122.register();
        org.kylebeep.legacyconnector.compat.tinkers.ClassicTinkers1122.contributeClientNames();
        org.kylebeep.legacyconnector.compat.invtweaks.InvTweaksContainers.register(); // members its coremod adds to vanilla containers
        org.kylebeep.legacyconnector.compat.endercore.EnderCoreElytra1122.register();
        org.kylebeep.legacyconnector.v1_12_2.client.RenderShift1122.generationSpaceDrawing =
                org.kylebeep.legacyconnector.compat.mods.customoregen.ConfiguredVeins::madeBy;
        // Fluidlogged API bridge: the held-fluid store for blocks without a waterlogged state (doors), both sides; only when the library is bridged
        org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.FluidloggedBridge1122.install();
        // Fluidlogged API bridge: waterlogged states of hosted fluidloggable blocks draw their dry models (client only)
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.client.FluidloggableModels1122.register();
    }

    /** Before the mod's class loads: static initializers read config files. */
    public static void beforeConstruct(String modId) {
        if (modId.equals("avp")) org.kylebeep.legacyconnector.compat.mods.avp.SavedEntityNames.repair(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get(),
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122::isGameEntity);
    }

    /** Before the mod's postInit: every mob is registered. */
    public static void beforePostInit(String modId) {
        org.kylebeep.legacyconnector.compat.tinkers.MeltingTable1122.beforePostInit(modId);
        if (modId.equals("avp")) org.kylebeep.legacyconnector.compat.mods.avp.SavedHosts.repair(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get(),
                org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122::hasStandInClass);
    }

    /** After the mod's postInit ran through; not when it failed. */
    public static void afterPostInit(String modId) {
        if (modId.equals("avp")) org.kylebeep.legacyconnector.compat.mods.avp.SavedHosts.saved(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        if (modId.equals("microblockcbe")) {
            var mod = org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(modId);
            if (mod != null && mod.mainClass != null) org.kylebeep.legacyconnector.compat.multipart.MultipartSaves1122.afterPostInit(mod.mainClass);
        }
    }

    public static void beforePreInit() {
        FoundryFluids1122.bind();
        org.kylebeep.legacyconnector.compat.tinkers.Tinkers1122On1710.createFluidHolders();
        FoundryClientApi1122.initialize();
    }

    /** After every mod's preInit (the other versions' and the native mods' items are registered), before the 1.12.2 registry events. */
    public static void beforeRegistryEvents() {
        org.kylebeep.legacyconnector.compat.tinkers.Tinkers1122On1710.bindContent();
    }

    /** Generated server data of the native-mod adapters (recipes and tags from the API libraries' add-on registrations). */
    public static void data(java.util.Map<String, java.util.function.Supplier<byte[]>> out) {
        org.kylebeep.legacyconnector.compat.farmersdelight.FarmersDelightNative1122.data(out);
    }

    /** Generated client files of the native-mod adapters, after those of the legacy mods and before their models' textures are listed. */
    public static void assets(java.util.Map<String, java.util.function.Supplier<byte[]>> out) {
        org.kylebeep.legacyconnector.compat.tinkers.PlainTools1122.contribute(out);
    }

    /** After every legacy postInit, before the 1.12.2 fluids get modern fluids. */
    public static void beforeFluids() {
        org.kylebeep.legacyconnector.compat.tinkers.MeltingTable1122.afterPostInits();
        org.kylebeep.legacyconnector.compat.tinkers.Tinkers1122On1710.bindFluidHolders();
    }

    /** After the 1.12.2 fluids got modern fluids (the end of the 1.12.2 afterPostInit). */
    public static void afterFluids() {
        org.kylebeep.legacyconnector.compat.tinkers.Tinkers1122On1710.copyRegistrations();
        org.kylebeep.legacyconnector.compat.tinkers.ClassicTinkers1122.register();
    }
}
