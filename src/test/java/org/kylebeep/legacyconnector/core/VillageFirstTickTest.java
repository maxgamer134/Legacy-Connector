package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

/** Which chunks a village's tile entity asks for before its first tick. */
class VillageFirstTickTest {
    private static final BoundingBox VILLAGE = new BoundingBox(0, 60, 0, 79, 90, 47);

    @Test
    void theVillagesChunksAndOneAroundThem() {
        long[] chunks = VillageFirstTick.chunks(VILLAGE, new BlockPos(8, 70, 8));
        assertEquals(7 * 5, chunks.length);
        assertTrue(Arrays.stream(chunks).anyMatch(c -> c == ChunkPos.asLong(-1, -1)));
        assertTrue(Arrays.stream(chunks).anyMatch(c -> c == ChunkPos.asLong(5, 3)));
    }

    @Test
    void aHugeVillageIsAskedForOnlyNearTheTileEntity() {
        long[] chunks = VillageFirstTick.chunks(new BoundingBox(-2000, 60, -2000, 2000, 90, 2000), new BlockPos(8, 70, 8));
        int across = 2 * VillageFirstTick.REACH + 1;
        assertEquals(across * across, chunks.length);
    }

    @Test
    void aVillageElsewhereInTheChunkIsNotItsOwn() {
        assertTrue(VillageFirstTick.near(VILLAGE, new BlockPos(-16, 70, 0)));
        assertFalse(VillageFirstTick.near(VILLAGE, new BlockPos(-17, 70, 0)));
        assertFalse(VillageFirstTick.near(VILLAGE, new BlockPos(0, 70, 64)));
    }
}
