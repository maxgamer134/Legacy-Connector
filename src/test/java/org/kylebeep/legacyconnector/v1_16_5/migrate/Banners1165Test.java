package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Banners1165Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** ATM7 run 24: Supplementaries fills its flag textures from BannerPattern.values() while resources load, before any world; it got none. */
    @Test
    void valuesBeforeAWorldAreVanillasPatternsAsAWorldLoadsThem() {
        BannerPattern[] values = Banners1165.values();
        assertTrue(values.length >= 40, "vanilla's patterns: " + values.length);
        BannerPattern creeper = new BannerPattern(Identifier.withDefaultNamespace("creeper"), "block.minecraft.banner.creeper");
        assertTrue(Arrays.asList(values).contains(creeper), "equal to the world's record");
        assertTrue(Arrays.stream(values).anyMatch(p -> p.assetId().getPath().equals("base")));
    }
}
