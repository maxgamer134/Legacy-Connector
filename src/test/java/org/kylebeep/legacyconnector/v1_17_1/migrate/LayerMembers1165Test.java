package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorMaterials;

/** Layer members 1.16.5 mods asked for (round 10, layer area): the empty tag container, the armor health table, the quad light offset, the full world type factory. */
class LayerMembers1165Test {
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
    void emptyContainerHasNoTags() {
        assertNotSame(TagContainer1171.host(), TagContainer1171.EMPTY);
        assertTrue(TagContainer1171.EMPTY.getOrEmpty(ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block"))).getAllTags().isEmpty());
    }

    @Test
    void healthPerSlotIs116sTable() {
        assertArrayEquals(new int[] {13, 15, 16, 11}, LegacyArmorMaterials.HEALTH_PER_SLOT);
    }

    @Test
    void lightOffsetIsTheSeventhIntOfEachBlockVertex() {
        // 1.21.1's BLOCK format: position (3), color (1), uv (2), light (1), normal (1) = 8 ints a vertex
        assertEquals(8, com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK.getVertexSize() / 4);
        assertEquals(6, org.kylebeep.legacyconnector.v1_16_5.client.pipeline.LightUtil1165.getLightOffset(0));
        assertEquals(30, org.kylebeep.legacyconnector.v1_16_5.client.pipeline.LightUtil1165.getLightOffset(3));
    }

    @Test
    void fullWorldTypeFactoryAnswersTheBasicCallWithEmptySettings() {
        String[] seen = new String[1];
        org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165.IChunkGeneratorFactory f = (biomes, settings, seed, gen) -> {
            seen[0] = gen;
            return null;
        };
        ((org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165.IBasicChunkGeneratorFactory) f).createChunkGenerator(null, null, 1L);
        assertEquals("", seen[0]);
    }
}
