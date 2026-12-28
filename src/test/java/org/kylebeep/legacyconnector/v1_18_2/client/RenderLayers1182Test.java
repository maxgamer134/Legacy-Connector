package org.kylebeep.legacyconnector.v1_18_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryDelegate1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;

/** Forge 40's views of the layer tests per block and fluid (patch of ItemBlockRenderTypes in Forge 1.18.2's sources). */
class RenderLayers1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aBlockWithoutAnEntryIsSolidAndTheMapIsACopy() {
        Map<RegistryDelegate1182<?>, Predicate<RenderType>> map = RenderLayers1182.getBlockLayerPredicatesView();
        Predicate<RenderType> glass = map.get(RegistryNames1182.delegate(Blocks.GLASS)), stone = map.get(RegistryNames1182.delegate(Blocks.STONE));
        assertTrue(glass.test(RenderType.cutout()));
        assertFalse(glass.test(RenderType.solid()));
        assertTrue(stone.test(RenderType.solid()), "no entry: the solid layer");
        assertFalse(stone.test(RenderType.cutout()));
        assertThrows(UnsupportedOperationException.class, () -> map.remove(RegistryNames1182.delegate(Blocks.GLASS)));

        Map<Block, ChunkRenderTypeSet> live = ItemBlockRenderTypes.BLOCK_RENDER_TYPES;
        ChunkRenderTypeSet was = live.get(Blocks.GLASS);
        try {
            live.put(Blocks.GLASS, ChunkRenderTypeSet.of(RenderType.translucent()));
            assertTrue(map.get(RegistryNames1182.delegate(Blocks.GLASS)).test(RenderType.cutout()), "a map a mod holds does not follow later changes");
            assertTrue(RenderLayers1182.getBlockLayerPredicatesView().get(RegistryNames1182.delegate(Blocks.GLASS)).test(RenderType.translucent()));
        } finally {
            live.put(Blocks.GLASS, was);
        }
        assertEquals(live.size(), map.size());
    }

    @Test
    void waterIsTranslucentAndLavaSolid() {
        Map<RegistryDelegate1182<?>, Predicate<RenderType>> map = RenderLayers1182.getFluidLayerPredicatesView();
        assertTrue(map.get(RegistryNames1182.delegate(Fluids.WATER)).test(RenderType.translucent()));
        assertTrue(map.get(RegistryNames1182.delegate(Fluids.LAVA)).test(RenderType.solid()));
        assertFalse(map.get(RegistryNames1182.delegate(Fluids.LAVA)).test(RenderType.translucent()));
    }
}
