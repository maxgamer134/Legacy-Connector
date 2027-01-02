package org.kylebeep.legacyconnector.v1_12_2.bridge;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.LongPredicate;

/**
 * Which chunks of one dimension are loaded and which of them are held. 1.12.2 held every refused chunk for as long as the server ran: a provider that
 * always says no kept every chunk a player ever loaded there. Here at most {@link #MOST} are held, and later ones unload as if nobody had asked.
 */
final class ChunkKeeper1122 {
    static final int MOST = 1024;

    /** What holds and releases a chunk. */
    interface Tickets {
        void hold(long chunk);

        void release(long chunk);
    }

    private final LongSet loaded = new LongOpenHashSet();
    private final LongSet held = new LongOpenHashSet();
    private boolean full;

    void loaded(long chunk) {
        loaded.add(chunk);
    }

    void unloaded(long chunk) {
        loaded.remove(chunk);
    }

    int held() {
        return held.size();
    }

    /** Asks about every loaded chunk. True the first time a chunk was refused and could not be held. */
    boolean pass(LongPredicate canDrop, Tickets tickets) {
        boolean first = false;
        // a copy: a provider may load a chunk while it answers
        for (long chunk : loaded.toLongArray()) {
            if (canDrop.test(chunk)) {
                if (held.remove(chunk)) tickets.release(chunk);
            } else if (!held.contains(chunk)) {
                if (held.size() < MOST) {
                    held.add(chunk);
                    tickets.hold(chunk);
                } else if (!full) {
                    full = first = true;
                }
            }
        }
        return first;
    }

    /** The dimension unloads: nothing stays held. */
    void close(Tickets tickets) {
        for (long chunk : held.toLongArray()) tickets.release(chunk);
        held.clear();
        loaded.clear();
    }
}
