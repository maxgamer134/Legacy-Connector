package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * 1.16's {@code BannerPattern} enum members (forward stage A1). Banner patterns are a data registry since 1.20.5: the patterns are the ones of
 * the running world, none before a world is open (a mod reading them while models load gets an empty list, as there are none to draw).
 */
public final class Banners1165 {
    private Banners1165() {}

    /** {@code BannerPattern.values()}: the running server's patterns, else (a client in a remote world) the client level's. */
    public static BannerPattern[] values() {
        try {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) return server.registryAccess().registryOrThrow(Registries.BANNER_PATTERN).stream().toArray(BannerPattern[]::new);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                RegistryAccess access = BannersClient1165.levelRegistries();   // client-only holder: never loaded on a dedicated server
                if (access != null) return access.registryOrThrow(Registries.BANNER_PATTERN).stream().toArray(BannerPattern[]::new);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // no registry yet: no patterns
        }
        return new BannerPattern[0];
    }

    /** {@code BannerPattern.getFilename()}: the texture name (1.21.1's asset id path). */
    public static String getFilename(BannerPattern pattern) {
        return pattern.assetId().getPath();
    }

    /** {@code BannerPattern.location(banner)}: the banner or shield texture of the pattern. */
    public static ResourceLocation location(BannerPattern pattern, boolean banner) {
        ResourceLocation id = pattern.assetId();
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "entity/" + (banner ? "banner/" : "shield/") + id.getPath());
    }
}
