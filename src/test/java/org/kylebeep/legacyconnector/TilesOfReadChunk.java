package org.kylebeep.legacyconnector;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.kylebeep.legacyconnector.core.ChunkBeingRead;

/** A finished chunk as the game has just read it from the disk: its block entities are made when it enters the world, or when somebody asks for that. */
public class TilesOfReadChunk extends LevelChunk implements ChunkBeingRead.Untold {
    public static final int X = ReadChunk.X * 16, Z = ReadChunk.Z * 16;
    /** What a reading on another thread left to do. */
    public final List<Runnable> later = new java.util.ArrayList<>();

    private TilesOfReadChunk(BlocksLevel level, PostLoadProcessor tiles) {
        super(level, new ChunkPos(ReadChunk.X, ReadChunk.Z), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0L, null, tiles, null);
    }

    public static TilesOfReadChunk with(BlocksLevel level, BlockEntity... tiles) {
        return new TilesOfReadChunk(level, chunk -> {
            for (BlockEntity tile : tiles) {
                tile.setLevel(level);
                chunk.getBlockEntities().put(tile.getBlockPos(), tile);
            }
        });
    }

    @Override
    public void legacyconnector$tellLater(Runnable mods) {
        later.add(mods);
    }

    public ChunkDataEvent.Load event() {
        return new ChunkDataEvent.Load(this, new CompoundTag(), ChunkType.LEVELCHUNK);
    }

    public static BlockPos at(int n) {
        return new BlockPos(X + n, 64, Z + n);
    }
}
