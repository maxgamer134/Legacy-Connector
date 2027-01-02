package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The land an old mod's village tile entity builds on. A tile entity that a village brought may finish the village in its first tick (a wall around all of it),
 * and 1.7.10 made the chunks it touched as it went. Here a read of a chunk nobody asked for answers air and a write loads it on the server thread, which stands
 * meanwhile. So the village's chunks are asked for when the tile entity is first looked at: the worker threads make them, and {@link FirstTickHold} keeps the
 * tick back until they are there.
 */
public final class VillageFirstTick {
    private VillageFirstTick() {}

    /** Beyond the village's own box, and the farthest from the tile entity that is asked for, in chunks. */
    static final int MARGIN = 1, REACH = 8;

    /** Long enough for {@link FirstTickHold#MAX_TICKS} and the tick after; then the chunks are the game's to keep or drop. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("legacyconnector_village_first_tick", Comparator.comparingLong(ChunkPos::toLong), 400);

    /** Asks for the chunks of the village around a generated tile entity; those that are not ready yet, or null where there is nothing to wait for. */
    public static long[] ask(ServerLevel level, BlockPos pos) {
        var villages = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        var starts = level.structureManager().startsForStructure(new ChunkPos(pos), s -> villages.wrapAsHolder(s).is(StructureTags.VILLAGE));
        var waiting = new LongArrayList();
        for (var start : starts) {
            if (!start.isValid() || !near(start.getBoundingBox(), pos)) continue;
            for (long at : chunks(start.getBoundingBox(), pos)) {
                ChunkPos chunk = new ChunkPos(at);
                if (ReadyChunks.ready(level, chunk.x, chunk.z)) continue;
                level.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk);
                waiting.add(at);
            }
        }
        return waiting.isEmpty() ? null : waiting.toLongArray();
    }

    /** Whether one of them is still to come. */
    public static boolean missing(ServerLevel level, long[] asked) {
        if (asked == null) return false;
        for (long at : asked) {
            if (!ReadyChunks.ready(level, ChunkPos.getX(at), ChunkPos.getZ(at))) return true;
        }
        return false;
    }

    /** Whether the village is the tile entity's: over it, or beside it by the margin. */
    static boolean near(BoundingBox box, BlockPos pos) {
        int more = MARGIN << 4;
        return pos.getX() >= box.minX() - more && pos.getX() <= box.maxX() + more && pos.getZ() >= box.minZ() - more && pos.getZ() <= box.maxZ() + more;
    }

    /** The box's chunks and the margin around them, within reach of the tile entity. */
    static long[] chunks(BoundingBox box, BlockPos at) {
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        var found = new LongArrayList();
        for (int x = Math.max((box.minX() >> 4) - MARGIN, cx - REACH); x <= Math.min((box.maxX() >> 4) + MARGIN, cx + REACH); x++) {
            for (int z = Math.max((box.minZ() >> 4) - MARGIN, cz - REACH); z <= Math.min((box.maxZ() >> 4) + MARGIN, cz + REACH); z++) found.add(ChunkPos.asLong(x, z));
        }
        return found.toLongArray();
    }
}
