package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlagSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A legacy tab is listed again each time it is selected, although neither features, permission nor registries changed: a performance mod that skips
 * builds with unchanged parameters kept the first listing, so a tab that follows a mod's own filter never changed.
 */
class CreativeTabRelistTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void eachListingCountsAsChangedAndSeesTheSameRegistries() {
        RegistryAccess game = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        FeatureFlagSet features = FeatureFlagSet.of();
        var first = CreativeTabBridge.relistParameters(features, false, game);
        var second = CreativeTabBridge.relistParameters(features, false, game);
        assertTrue(first.needsUpdate(second.enabledFeatures(), second.hasPermissions(), second.holders()));
        assertTrue(first.needsUpdate(features, false, game));
        assertSame(BuiltInRegistries.ITEM, ((RegistryAccess) second.holders()).lookupOrThrow(Registries.ITEM));
    }
}
