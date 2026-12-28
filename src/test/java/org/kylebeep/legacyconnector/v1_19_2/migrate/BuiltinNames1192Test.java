package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod that names one of the game's own world generation objects by the object (1.18.2/1.19.2 biome modifications) gets its id back. */
class BuiltinNames1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aWantedConfiguredFeatureWithoutAPlacedOneGetsATwin() {
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
        var feature = lookup.lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(net.minecraft.data.worldgen.features.VegetationFeatures.PATCH_GRASS).value();
        var id = net.minecraft.resources.Identifier.parse("my:ore");
        var other = net.minecraft.resources.Identifier.parse("my:other");
        var out = WorldgenData1192.withTwins(Map.of(), Map.of(id, feature, other, feature), id::equals);
        assertEquals(java.util.Set.of(id), out.keySet());
        assertSame(feature, out.get(id).feature().value());
        // a placed feature the mod registered itself stays
        PlacedFeature own = new PlacedFeature(net.minecraft.core.Holder.direct(feature), List.of());
        assertSame(own, WorldgenData1192.withTwins(Map.of(id, own), Map.of(id, feature), k -> true).get(id));
    }

    @Test
    void anObjectReadFromAHolderBeforeAWorldHasItsName() {
        PlacedFeature grass = BuiltinRegistries1192.<PlacedFeature>referenceLookup(Registries.PLACED_FEATURE)
                .get(VegetationPlacements.PATCH_GRASS_PLAIN).orElseThrow().value();
        assertEquals(VegetationPlacements.PATCH_GRASS_PLAIN.identifier(), BuiltinRegistries1192.nameOf(Registries.PLACED_FEATURE, grass));
        // the same object asked about in another registry, and an object of no registry
        assertNull(BuiltinRegistries1192.nameOf(Registries.CONFIGURED_CARVER, grass));
        assertNull(BuiltinRegistries1192.nameOf(Registries.PLACED_FEATURE, new PlacedFeature(grass.feature(), List.of())));
        assertNull(BuiltinRegistries1192.nameOf(Registries.PLACED_FEATURE, null));
    }
}
