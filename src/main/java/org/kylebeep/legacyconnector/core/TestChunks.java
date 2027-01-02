package org.kylebeep.legacyconnector.core;

import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The chunks a test run holds loaded and entity ticking, with a ticket of its own type: a mod's data pack may run {@code forceload remove all} every
 * tick, which empties force-loaded chunks again. Server thread only; never used while someone plays.
 */
public final class TestChunks {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("legacyconnector_test", Comparator.comparingLong(ChunkPos::toLong));
    /** A region ticket's distance that makes its chunk entity ticking (level 31, as a forced chunk). */
    private static final int DISTANCE = 2;
    private static final Map<ServerLevel, Set<ChunkPos>> HELD = new IdentityHashMap<>();
    private static boolean listening;

    private TestChunks() {}

    /** Holds the chunk (it is made and loaded in the ticks that follow, or by the caller's {@code getChunk}); false when already held. */
    public static boolean hold(ServerLevel level, ChunkPos at) {
        if (!listening) {
            listening = true;
            // a level without players and force-loaded chunks stops ticking its entities after a while
            NeoForge.EVENT_BUS.addListener((LevelTickEvent.Pre e) -> {
                if (e.getLevel() instanceof ServerLevel l && HELD.containsKey(l)) l.resetEmptyTime();
            });
        }
        if (!HELD.computeIfAbsent(level, k -> new HashSet<>()).add(at)) return false;
        level.getChunkSource().addRegionTicket(TICKET, at, DISTANCE, at, true);
        return true;
    }

    /** Lets a held chunk go; one that is not held is left as it is. */
    public static void release(ServerLevel level, ChunkPos at) {
        Set<ChunkPos> held = HELD.get(level);
        if (held == null || !held.remove(at)) return;
        level.getChunkSource().removeRegionTicket(TICKET, at, DISTANCE, at, true);
        if (held.isEmpty()) HELD.remove(level);
    }
}
