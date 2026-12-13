package org.kylepitcock.legacyconnector.compat;

import org.kylepitcock.legacyconnector.compat.tinkers.FoundryTinkers1710;

/** Registration points for the narrowly scoped 1.7.10 native-mod adapters (each one labelled and keyed by mod id in its own class). */
public final class Compat1710 {
    private Compat1710() {}

    /** Run before the ore dictionary tags and recipes are generated. */
    public static void beforeRecipes() {
        org.kylepitcock.legacyconnector.compat.mods.redpower.RedPowerOreNames.register();
        org.kylepitcock.legacyconnector.compat.mods.redpower.RedPowerCopper.register();
    }

    public static void register() {
        FoundryTinkers1710.register();
        org.kylepitcock.legacyconnector.compat.invtweaks.InvTweaksContainers.register(); // members its coremod adds to vanilla containers
        org.kylepitcock.legacyconnector.compat.tinkers.TinkersMetals1710.register();
        // crushers share recipes (the first registered machine's recipe wins for an input both have)
        org.kylepitcock.legacyconnector.compat.thermalexpansion.Pulverizer1710.register();
        org.kylepitcock.legacyconnector.compat.rotarycraft.Grinder1710.register();
        org.kylepitcock.legacyconnector.compat.thermalexpansion.InductionSmelter1710.register();
        org.kylepitcock.legacyconnector.compat.tinkers.SmelteryAlloys1710.register();
        org.kylepitcock.legacyconnector.compat.enderio.EnderIOHubMachines.register(); // SAG Mills and Alloy Smelters of both versions
        org.kylepitcock.legacyconnector.compat.betterquesting.QuestBookBridge.register();
        org.kylepitcock.legacyconnector.compat.hqm.HqmBridge.register();
        org.kylepitcock.legacyconnector.compat.thaumcraft.Tc4NeiAllResearch.register();
        org.kylepitcock.legacyconnector.compat.thaumcraft.Tc4FluxInTc6.register(); // TC4 flux is TC6 aura flux when both run
        org.kylepitcock.legacyconnector.compat.rple.LightColors.register(); // RPLE block light colors for Colorful Lighting
    }
}
