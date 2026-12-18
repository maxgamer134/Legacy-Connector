package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge had one IForgeRegistry per registry and mods compare them by identity: Placebo posts its registry events only when
 * {@code event.getForgeRegistry() == ForgeRegistries.ITEMS}. A new wrapper per call never matched and its registrations were silently skipped.
 */
class CanonicalWrapper1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aRegistryIsWrappedByItsForgeRegistriesConstant() {
        assertSame(ForgeRegistries.ITEMS, ForgeApi1201.wrap(BuiltInRegistries.ITEM));
        assertSame(ForgeRegistries.BLOCKS, ForgeApi1201.wrap(BuiltInRegistries.BLOCK));
        assertSame(ForgeApi1201.wrap(BuiltInRegistries.ITEM), ForgeApi1201.wrap(BuiltInRegistries.ITEM));
    }
}
