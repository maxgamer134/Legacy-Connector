package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A 1.16 mod's direct {@code IChunk.setBlockState} during world generation. 1.16's feature step reached chunks up to 8 away, the outer ones still
 * before their terrain; a structure piece or processor that wrote one block into such a chunk (Repurposed Structures' pieces and its
 * CloseOffAirSourcesProcessor write into whichever chunk the block falls in) wrote into the chunk's empty sections, and 1.16's noise fill, which sets
 * only its non-air blocks, kept that block wherever the terrain came out as air. Since 1.18 such a chunk may be filling its terrain on a background
 * thread ({@code wgen_fill_noise}), and 1.21.1's PalettedContainer check stops the server on the race. A write into a chunk whose terrain is not
 * filled yet is queued on that chunk and applied when its noise step has finished, where the noise left air: the result 1.16's order gave.
 */
public final class ChunkWrites1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ChunkWrites1165");
    private static final AtomicInteger REPORTED = new AtomicInteger();
    private static final AtomicInteger APPLIED = new AtomicInteger();

    private ChunkWrites1165() {}

    /** Writes queued on chunks whose terrain is not filled yet; weak, so a chunk dropped before its noise step takes its queue with it. */
    private static final java.util.Map<ChunkAccess, Pending> PENDING = new java.util.WeakHashMap<>();

    private static final class Pending {
        final java.util.List<BlockPos> positions = new java.util.ArrayList<>();
        final java.util.List<BlockState> states = new java.util.ArrayList<>();
        /** The noise step has finished; the persisted status may not say so yet. */
        boolean filled;
    }

    /** {@code chunk.setBlockState(pos, state, moved)}; null (no previous state) when the write is queued until the chunk's terrain is filled. */
    public static BlockState setBlockState(ChunkAccess chunk, BlockPos pos, BlockState state, boolean moved) {
        if (!writable(chunk)) {
            synchronized (PENDING) {
                Pending p = PENDING.computeIfAbsent(chunk, c -> new Pending());
                if (!p.filled) {
                    p.positions.add(pos.immutable());
                    p.states.add(state);
                    int n = REPORTED.incrementAndGet();
                    if (n == 100 || n == 1000 || n == 10000)
                        LOG.info("{} writes of legacy 1.16 mods queued on chunks before their terrain so far, {} applied", n, APPLIED.get());
                    if (n <= 5)
                        LOG.info("A legacy 1.16 mod wrote {} at {} into chunk {} before its terrain was generated (status {}); applied once the terrain is "
                                + "filled, where it left air, as 1.16's noise fill kept it", state, pos, chunk.getPos(), chunk.getPersistedStatus());
                    return null;
                }
            }
            // the terrain is filled and the step's status not yet recorded: nothing else writes the chunk now
        }
        return chunk.setBlockState(pos, state, moved ? 64 : 0);
    }

    /** The chunk's noise step has finished: its queued writes go in where the terrain left air. Returns how many were written. */
    public static int terrainFilled(ChunkAccess chunk) {
        Pending p;
        synchronized (PENDING) {
            p = PENDING.get(chunk);
            if (p == null) return 0;
            p.filled = true;
        }
        int written = 0;
        for (int i = 0; i < p.positions.size(); i++) {
            BlockPos pos = p.positions.get(i);
            if (!chunk.getBlockState(pos).isAir()) continue;
            chunk.setBlockState(pos, p.states.get(i), false ? 64 : 0);
            written++;
        }
        APPLIED.addAndGet(written);
        synchronized (PENDING) {
            // the entry stays, marked filled: a write that comes before the step's status is recorded goes straight in (weak: freed with the chunk)
            p.positions.clear();
            p.states.clear();
        }
        return written;
    }

    /** A level chunk, or a proto chunk whose noise step has finished. */
    static boolean writable(ChunkAccess chunk) {
        return !(chunk instanceof ProtoChunk) || chunk.getPersistedStatus().isOrAfter(ChunkStatus.NOISE);
    }
}
