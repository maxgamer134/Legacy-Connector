package org.kylepitcock.legacyconnector.compat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylepitcock.legacyconnector.compat.forestry.ApiaristArmor;
import org.kylepitcock.legacyconnector.compat.forestry.Backpacks;
import org.kylepitcock.legacyconnector.compat.forestry.ForestryBridge;
import org.kylepitcock.legacyconnector.compat.forestry.ForestryRecipes;
import org.kylepitcock.legacyconnector.compat.forestry.genetics.SpeciesData;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;

/**
 * Wiring of the library bridges that live under compat/ (a legacy library's API on its modern replacement): their generated pack parts,
 * capabilities and client hooks. Called once from the mod constructor; each bridge checks itself whether it runs.
 */
public final class LibraryCompat {
    private LibraryCompat() {}

    public static void init(IEventBus modBus) {
        // Forestry 4.x API on Forestry CE: species, genera, lang, fuels and backpack models; mutations and machine recipes in the recipe pack.
        // Its classes link against Forestry CE's API, so they are only touched when Forestry CE is installed (NoClassDefFoundError otherwise).
        if (forestryInstalled()) Forestry.init(modBus);
        // Tetra materials for other mods' metals and gems (the contributor checks itself whether Tetra is loaded)
        GeneratedPack.addLateContributor(new org.kylepitcock.legacyconnector.compat.tetra.TetraMaterials());
        // their names read as gibberish while a progress mod (Databank) still cloaks the material's item
        if (FMLEnvironment.dist.isClient()) org.kylepitcock.legacyconnector.compat.tetra.TetraCloaks.Client.register();
    }

    private static boolean forestryInstalled() {
        try {
            return net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded("forestry");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final class Forestry {
        static void init(IEventBus modBus) {
            GeneratedPack.addContributor(SpeciesData.DATA);
            GeneratedPack.addContributor(ForestryRecipes.FUEL_DATA);
            GeneratedPack.addContributor(Backpacks.ASSETS);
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
        }
    }
}
