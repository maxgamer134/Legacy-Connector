package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.MapWorld1122;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12's {@code Chunk.tileEntities}: every tile entity of the chunk by position. */
class ChunkTileMap1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class OneChest extends LevelChunk {
        BlockEntity chest;

        private OneChest() {
            super((Level) null, (ChunkPos) null);
        }

        @Override
        public Set<net.minecraft.core.BlockPos> getBlockEntitiesPos() {
            return Set.of(chest.getBlockPos());
        }

        @Override
        public BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) {
            return pos.equals(chest.getBlockPos()) ? chest : null;
        }
    }

    /** The game's own chests are tile entities of the chunk like any mod's. */
    @Test
    void theMapHoldsTheGamesTileEntitiesToo() throws Exception {
        var access = Allocated.of(OneChest.class);
        access.chest = new ChestBlockEntity(new net.minecraft.core.BlockPos(3, 64, 5), Blocks.CHEST.defaultBlockState());
        Allocated.set(access, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        var chunk = Chunk.mcc$of(MapWorld1122.empty(), access);

        assertTrue(Chunk.mcc$get$tileEntities(chunk).containsKey(new BlockPos(3, 64, 5)));
    }
}
