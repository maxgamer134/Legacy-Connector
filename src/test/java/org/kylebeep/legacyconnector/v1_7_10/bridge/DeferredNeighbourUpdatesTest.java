package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The neighbour updates that wait for a chunk come back from the save with the block that caused them. */
class DeferredNeighbourUpdatesTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theSourceIsSaved() {
        var told = new LinkedHashMap<DeferredGenWrites.Telling, BlockState>();
        var low = new BlockPos(-30_000_000 + 5, -64, 29_999_999);
        var high = new BlockPos(-1, 319, -16);
        told.put(new DeferredGenWrites.Telling(low.asLong(), false), Blocks.REDSTONE_BLOCK.defaultBlockState());
        told.put(new DeferredGenWrites.Telling(high.asLong(), false), Blocks.OAK_FENCE.defaultBlockState());
        // the palette is shared with the waiting blocks
        var palette = new LinkedHashMap<BlockState, Integer>();
        palette.put(Blocks.STONE.defaultBlockState(), 0);
        var saved = new IntArrayList();
        DeferredGenWrites.saveTold(told, palette, saved);

        var back = new LinkedHashMap<BlockPos, BlockState>();
        assertEquals(2, DeferredGenWrites.eachTold(saved.toIntArray(), palette.keySet().toArray(new BlockState[0]), back::put));
        assertEquals(List.of(low, high), List.copyOf(back.keySet()));
        assertEquals(List.of(Blocks.REDSTONE_BLOCK.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState()), List.copyOf(back.values()));
    }

    @Test
    void aSaveWithoutThemAndAnUnknownNumberAreFine() {
        BlockState[] palette = {Blocks.STONE.defaultBlockState()};
        assertEquals(0, DeferredGenWrites.eachTold(new int[0], palette, (pos, state) -> {}));
        assertEquals(0, DeferredGenWrites.eachTold(new int[] {1, 2, 3, 7}, palette, (pos, state) -> {}));
    }
}
