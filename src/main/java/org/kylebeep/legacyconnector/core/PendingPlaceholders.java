package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The note a chunk keeps for a block with a block entity that generation wrote and that no block entity was made for yet ({@code id: DUMMY}). A loaded
 * chunk that takes that block away again before the note was used ({@code LevelChunk.removeBlockEntity} drops made block entities only) logged two
 * warnings a block when it got its ticks ("Tried to load a DUMMY block entity ... found block air"). The note goes with the block; one that holds data
 * stays as the game left it.
 */
public final class PendingPlaceholders {
    private PendingPlaceholders() {}

    public static void removed(Map<BlockPos, CompoundTag> pending, BlockPos pos) {
        if (pending.isEmpty()) return;
        CompoundTag note = pending.get(pos);
        if (note == null || !"DUMMY".equals(note.getString("id"))) return;
        pending.remove(pos);
        // a block with a block entity was placed and is taken away before anything used it: who does that is what a report of missing blocks needs
        if (named < NAMED) {
            named++;
            LOG.info("The block with a block entity at {} was replaced before it was used, from {}", pos, writers(StackWalker.getInstance()
                    .walk(frames -> frames.map(f -> f.getClassName() + "." + f.getMethodName()).limit(40).toList())));
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final int NAMED = 6;
    private static volatile int named;

    /** The frames that are neither the game's chunk nor this note. */
    static String writers(List<String> frames) {
        return frames.stream().filter(f -> !f.contains("PendingPlaceholders") && !f.startsWith("net.minecraft.world.level.chunk."))
                .limit(8).collect(Collectors.joining(" < "));
    }
}
