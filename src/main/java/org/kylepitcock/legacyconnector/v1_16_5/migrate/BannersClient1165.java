package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;

/** The client half of {@link Banners1165}: only reached on a client, so the common helper links on a dedicated server. */
final class BannersClient1165 {
    private BannersClient1165() {}

    /** The registries of the level the client is in, or null. */
    static RegistryAccess levelRegistries() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.level != null ? mc.level.registryAccess() : null;
    }
}
