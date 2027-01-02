package org.kylebeep.legacyconnector.v1_16_5.migrate;

/** Forge 36 members mods need that NeoForge 1.21.1 lacks (found by the compatibility probe). */
public final class Probed1165 {
    private Probed1165() {}

    /** Forge's selective reload of a few resource types: the game reloads its resource packs as a whole. */
    public static void refreshResources(net.minecraft.client.Minecraft minecraft, VanillaResourceType1165[] types) {
        minecraft.reloadResourcePacks();
    }
}
