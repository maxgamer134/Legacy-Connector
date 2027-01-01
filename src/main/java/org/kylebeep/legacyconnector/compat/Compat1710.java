package org.kylebeep.legacyconnector.compat;

import org.kylebeep.legacyconnector.compat.tinkers.FoundryTinkers1710;

/** Registration points for the narrowly scoped 1.7.10 native-mod adapters (each one labelled and keyed by mod id in its own class). */
public final class Compat1710 {
    private Compat1710() {}

    /** Run before the ore dictionary tags and recipes are generated. */
    public static void beforeRecipes() {
        // both look through every item for RedPower 2's 1.2.5 classes, which makes the 1.7.10 form of the whole vanilla item list first (seconds of a start)
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) return;
        org.kylebeep.legacyconnector.compat.mods.redpower.RedPowerOreNames.register();
        org.kylebeep.legacyconnector.compat.mods.redpower.RedPowerCopper.register();
    }

    /** Before the 1.7.10 mods' preInit (the native registries are complete). */
    public static void beforePreInit() {
        org.kylebeep.legacyconnector.compat.tinkers.TinkersStatics1710.fill();
    }

    public static void register() {
        FoundryTinkers1710.register();
        org.kylebeep.legacyconnector.compat.backport.BackportMicroblocks.register(); // microblocks of copies that are switched off
        org.kylebeep.legacyconnector.compat.multipart.MultipartSaves1710.register(); // blocks of parts that an earlier build saved
        org.kylebeep.legacyconnector.compat.enderio.EnderIO1710On1122.register(); // declared bridge: a hosted 1.12.2 EnderIO answers 1.7.10 add-ons
        org.kylebeep.legacyconnector.compat.invtweaks.InvTweaksContainers.register(); // members its coremod adds to vanilla containers
        org.kylebeep.legacyconnector.compat.betterquesting.QuestBookBridge.register();
        org.kylebeep.legacyconnector.compat.hqm.HqmBridge.register();
        org.kylebeep.legacyconnector.compat.rple.LightColors.register(); // RPLE block light colors for Colorful Lighting
    }
}
