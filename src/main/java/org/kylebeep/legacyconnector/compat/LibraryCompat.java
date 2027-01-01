package org.kylebeep.legacyconnector.compat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.compat.forestry.ApiaristArmor;
import org.kylebeep.legacyconnector.compat.forestry.BackpackLists;
import org.kylebeep.legacyconnector.compat.forestry.Backpacks;
import org.kylebeep.legacyconnector.compat.forestry.ForestryBridge;
import org.kylebeep.legacyconnector.compat.forestry.ForestryRecipes;
import org.kylebeep.legacyconnector.compat.forestry.genetics.SpeciesData;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/**
 * Wiring of the library bridges that live under compat/ (a legacy library's API on its modern replacement): their generated pack parts,
 * capabilities and client hooks. Called once from the mod constructor; each bridge checks itself whether it runs.
 */
public final class LibraryCompat {
    private LibraryCompat() {}

    public static void init(IEventBus modBus) {
        // Forestry 4.x API on Forestry CE: species, genera, lang, fuels and backpack models; mutations and machine recipes in the recipe pack.
        // Its classes link against Forestry CE's API, so they are only touched when Forestry CE is installed (NoClassDefFoundError otherwise).
        if (forestryInstalled()) {
            try {
                Forestry.init(modBus);
            } catch (LinkageError e) { // an optional bridge must never stop the layer itself from being constructed
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Forestry bridge not started: {}", e.toString());
            }
        }
    }

    /** The messages 1.7.10 mods sent to a library whose place a bridge takes; after their postInit. */
    public static void messages1710() {
        if (forestryInstalled() && ForestryBridge.active()) BackpackLists.messages();
    }

    /** Asked by the 1.20.1 runtime in NeoForge's own registration event, after the capabilities NeoForge has itself. */
    public static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        org.kylebeep.legacyconnector.core.NativeMods.startOptional("mekanism", () -> org.kylebeep.legacyconnector.compat.mekanism.ChemicalCapabilities.register(event));
    }

    /** The capability of a type that an installed library still has under its 1.20.1 name, with the library's own keys; null for any other type. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability<?> capability(String type) {
        if (!type.startsWith("mekanism/") || !org.kylebeep.legacyconnector.core.NativeMods.isLoaded("mekanism")) return null;
        return switch (type) {
            case "mekanism/api/energy/IStrictEnergyHandler" -> new org.kylebeep.legacyconnector.compat.mekanism.EnergyCapability().get();
            case "mekanism/api/radiation/capability/IRadiationShielding" -> new org.kylebeep.legacyconnector.compat.mekanism.RadiationCapability().get();
            default -> null;
        };
    }

    private static boolean forestryInstalled() {
        try {
            // the MODERN Forestry, not the legacy one: a translated Forestry 4.x has the same mod id, and its presence alone made the
            // bridge classes load against an API that is not there (NoClassDefFoundError in the mod constructor, every pack with legacy
            // Forestry and no modern Forestry)
            return org.kylebeep.legacyconnector.core.NativeMods.isLoaded("forestry");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final class Forestry {
        static void init(IEventBus modBus) {
            GeneratedPack.addContributor(SpeciesData.DATA);
            GeneratedPack.addContributor(ForestryRecipes.FUEL_DATA);
            GeneratedPack.addContributor(Backpacks.ASSETS);
            GeneratedPack.addContributor((type, out) -> {
                if (ForestryBridge.active()) BackpackLists.DATA.contribute(type, out);
            });
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(forestry.api.core.backpacks.BackpackStowEvent.class, e -> {
                if (ForestryBridge.active()) Backpacks.stow(e);
            });
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(forestry.api.core.backpacks.BackpackResupplyEvent.class, e -> {
                if (ForestryBridge.active()) Backpacks.resupply(e);
            });
            GeneratedPack.addRecipeContributor(SpeciesData.MUTATIONS);
            GeneratedPack.addRecipeContributor(ForestryRecipes.RECIPE_DATA);
            modBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, e -> {
                if (ForestryBridge.active()) ApiaristArmor.registerCapabilities(e);
            });
            if (FMLEnvironment.dist.isClient()) Client.init(modBus);
        }
    }

    private static final class Client {
        static void init(IEventBus modBus) {
            modBus.addListener(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item.class, Backpacks::registerItemColors);
            GeneratedPack.addLateContributor(org.kylebeep.legacyconnector.compat.forestry.genetics.TreeClient.MODELS);
        }
    }
}
