package org.kylebeep.legacyconnector.compat.forestry;

import forestry.api.core.ItemGroups;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.FlowerManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.HiveManager;
import legacyconnector.v1_7_10.forestry.api.core.ForestryAPI;
import legacyconnector.v1_7_10.forestry.api.core.Tabs;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.storage.BackpackManager;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;
import legacyconnector.v1_7_10.forestry.api.arboriculture.TreeManager;
import org.kylebeep.legacyconnector.compat.forestry.machines.ForestryMachines;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.compat.forestry.genetics.BeeRoot;
import org.kylebeep.legacyconnector.compat.forestry.genetics.FlowerProviders;
import org.kylebeep.legacyconnector.compat.forestry.genetics.LegacyAlleles;
import org.kylebeep.legacyconnector.compat.forestry.genetics.ModernGenomes;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeTextures;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeRoot;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeFactory;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeAlleles;
import org.kylebeep.legacyconnector.compat.forestry.genetics.ModernTrees;
import org.kylebeep.legacyconnector.compat.forestry.genetics.Mutations;
import org.kylebeep.legacyconnector.compat.forestry.housing.Errors;
import org.kylebeep.legacyconnector.core.LegacyConfig;

/**
 * The Forestry bridge: legacy {@code forestry.api} (Forestry 4.x for 1.7.10) on Forestry Community Edition for 1.21.1 (3.0.0-alpha9),
 * the way Baubles runs on Curios. Every manager class of the legacy API calls {@link #install()} from its static initializer, so whichever
 * a legacy mod touches first fills them all.
 *
 * <p>Bees: legacy species, effects, flower types and mutations become modern Forestry content (data for species, genera and mutations;
 * code registrations for effects, jubilances and flower types, {@link LegacyForestryPlugin}); legacy housings run modern Forestry's
 * beekeeping logic, and their hives generate ({@link Hives}). Machines: legacy recipes become modern machine recipes ({@link ForestryRecipes}). Backpacks are Forestry's own.
 * Trees: saplings, pollen, leaves and growth are modern Forestry's, with the old genes it has no more as chromosomes of their own; legacy species, fruits and
 * mutations become its content as those of bees do. Butterflies, circuits and farms are not bridged: their managers stay null, as on a Forestry 4.x install
 * without those plugins.
 */
public final class ForestryBridge {
    private ForestryBridge() {}

    private static volatile boolean installed, machinesComing;

    /** Whether the bridge runs: the "forestry" bridge is enabled and modern Forestry is installed. */
    public static boolean active() {
        try {
            return LegacyConfig.bridgeEnabled("forestry") && org.kylebeep.legacyconnector.core.NativeMods.isLoaded("forestry");
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void install() {
        if (installed) return;
        synchronized (ForestryBridge.class) {
            if (installed) return;
            installed = true;
            if (!active()) return;
            try {
                doInstall();
            } catch (RuntimeException | LinkageError e) {
                AlleleRegistry.LOG.error("Forestry bridge could not be installed", e);
            }
        }
    }

    private static void doInstall() {
        ForestryAPI.instance = ForestryBridge.class;
        ForestryAPI.enabledPlugins.add("CORE");
        ForestryAPI.enabledPlugins.add("APICULTURE");
        ForestryAPI.enabledPlugins.add("ARBORICULTURE");
        ForestryAPI.enabledPlugins.add("FACTORY");
        ForestryAPI.enabledPlugins.add("STORAGE");
        ForestryAPI.errorStateRegistry = new Errors.Registry();

        // genetics
        AlleleRegistry reg = new AlleleRegistry();
        AlleleManager.alleleRegistry = reg;
        AlleleManager.climateHelper = new Mutations.ClimateHelper();
        AlleleManager.alleleFactory = new Mutations.AlleleFactory();
        LegacyAlleles.registerBuiltins(reg);
        FlowerManager.flowerRegistry = new FlowerProviders.Registry();

        // bees
        BeeRoot root = new BeeRoot();
        BeeManager.beeRoot = root;
        reg.registerSpeciesRoot(root);
        BeeManager.beeFactory = new Mutations.BeeFactory();
        BeeManager.beeMutationFactory = new Mutations.MutationFactory();
        BeeManager.jubilanceFactory = new Mutations.JubilanceFactory();
        BeeManager.armorApiaristHelper = new ApiaristArmor();
        BeeManager.villageBees = new java.util.ArrayList[] {new java.util.ArrayList<>(), new java.util.ArrayList<>()};
        ModernGenomes.registerAliases();
        BeeRoot.listen();

        // trees
        TreeAlleles.register(reg);
        ModernTrees.registerAliases(reg);
        TreeRoot trees = new TreeRoot();
        TreeFactory factory = new TreeFactory();
        TreeManager.treeRoot = trees;
        TreeManager.treeFactory = factory;
        TreeManager.treeMutationFactory = factory;
        TreeManager.woodItemAccess = factory;
        reg.registerSpeciesRoot(trees);
        TreeRoot.listen();
        ForestryAPI.textureManager = new TreeTextures();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new org.kylebeep.legacyconnector.compat.forestry.genetics.TreeClient.Icons());
        HiveManager.hiveRegistry = new Hives.Registry(() -> forestry.core.platform.config.ForestryConfig.SERVER.wildHiveSpawnRate.get());
        HiveManager.genHelper = new Hives.GenHelper();
        org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.BRIDGED.add(org.kylebeep.legacyconnector.compat.forestry.housing.HousingTile::of);
        org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.BRIDGED.add(org.kylebeep.legacyconnector.compat.forestry.genetics.LeavesTile::of);

        // tabs: legacy items in Forestry's tabs are listed in modern Forestry's
        Tabs.tabApiculture = CreativeTabs.mcc$mirror("apiculture", () -> tabId(ItemGroups.tabApiculture));
        Tabs.tabArboriculture = CreativeTabs.mcc$mirror("arboriculture", () -> tabId(ItemGroups.tabArboriculture));
        Tabs.tabLepidopterology = CreativeTabs.mcc$mirror("lepidopterology", () -> tabId(ItemGroups.tabLepidopterology));

        // machines, storage
        ForestryRecipes.install();
        BackpackManager.backpackInterface = new Backpacks();
        Backpacks.installOwn();
        // Forestry 4's registry names (findItem("Forestry", ...), recipe entries) as the CE items
        int names = LegacyItemNames.install();
        LegacyFluidNames.install();
        if (!machinesComing) LegacyBlockNames.install(); // no 1.7.10 mod runs: a saved world may still have the names
        AlleleRegistry.LOG.info("Forestry bridge installed: legacy forestry.api runs on Forestry {}; {} Forestry 4 item names mapped",
                ModList.get().getModContainerById("forestry").map(c -> c.getModInfo().getVersion().toString()).orElse("?"), names);
    }

    /**
     * Before the 1.7.10 mods' preInit: the machines Forestry CE no longer has ({@link ForestryMachines}; two of them need to know which mods there are), and
     * then the names of Forestry 4's blocks, which place them.
     */
    public static void installBlocks() {
        if (!active()) return;
        org.kylebeep.legacyconnector.compat.forestry.genetics.OwnCondition.register();
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) return;
        machinesComing = true;
        install();
        ForestryMachines.register();
        AlleleRegistry.LOG.info("{} Forestry 4 block names mapped", LegacyBlockNames.install());
    }

    private static String tabId(CreativeModeTab tab) {
        if (tab == null) return null;
        var key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key == null ? null : key.toString();
    }
}
