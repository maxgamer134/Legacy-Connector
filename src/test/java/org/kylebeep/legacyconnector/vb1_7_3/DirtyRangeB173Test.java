package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Beta's markBlocksDirty (fd.b with six numbers) told every listener to draw the range anew; the column form (fd.h) sorts its two heights first. A server here
 * sends the tile data of the range: a block without any looks the same on the client, however often it is named.
 */
class DirtyRangeB173Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
    }

    static final class Seen extends World {
        final List<String> drawn = new ArrayList<>();

        @Override
        public void blockUpdateEvent(int x, int y, int z) {
            drawn.add(x + "," + y + "," + z);
        }
    }

    private static Seen world() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(-1, 64, 0), Blocks.FURNACE.defaultBlockState(), new BlockPos(0, 66, 0), Blocks.STONE.defaultBlockState(),
                new BlockPos(5, 64, 0), Blocks.STONE.defaultBlockState()));
        var tiles = new HashMap<BlockPos, BlockEntity>();
        for (var at : List.of(new BlockPos(-1, 64, 0), new BlockPos(0, 68, 0), new BlockPos(0, 90, 0))) {
            level.put(at, Blocks.FURNACE.defaultBlockState());
            tiles.put(at, new FurnaceBlockEntity(at, Blocks.FURNACE.defaultBlockState()));
        }
        level.withServer();
        Allocated.set(level.getChunk(0, 0), ChunkAccess.class, "blockEntities", tiles);
        var world = new Seen();
        Allocated.set(world, World.class, "mcc$level", (Level) level);
        return world;
    }

    @Test
    void theTileDataOfTheRangeIsSentAndNothingElse() throws Exception {
        var world = world();
        world.setBlocksDirty(-1, 64, 0, 0, 68, 0);
        assertEquals(Set.of("-1,64,0", "0,68,0"), Set.copyOf(world.drawn), "neither the stone nor the furnace above the range");
        assertEquals(2, world.drawn.size());
    }

    @Test
    void aColumnTakesItsHeightsInEitherOrder() throws Exception {
        for (int[] y : new int[][] {{60, 70}, {70, 60}}) {
            var world = world();
            world.setBlocksDirty(0, 0, y[0], y[1]);
            assertEquals(List.of("0,68,0"), world.drawn);
        }
    }
}
