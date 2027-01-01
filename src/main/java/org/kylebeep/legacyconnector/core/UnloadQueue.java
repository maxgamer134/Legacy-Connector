package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;

/**
 * The chunks an old mod wants unloaded (1.7.10 {@code ChunkProviderServer.chunksToUnload}), by their packed position. The old game worked off a hundred of them in
 * each tick, and mods also do that themselves until nothing is left. Today the game alone decides when a chunk goes, so working one off only takes back what this
 * layer holds; for the rest of the tick the mod finds the chunk gone, as it did after an unload, and after that whatever is still loaded is there again.
 */
public final class UnloadQueue {
    private static final int AT_ONCE = 100;
    private final Set<Long> asked = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<Long> gone = ConcurrentHashMap.newKeySet();
    private int goneIn;

    /** The one set, which mods fill and empty themselves. */
    public Set<Long> asked() {
        return asked;
    }

    /** Takes up to a hundred chunks out, after those that somebody keeps loaded; each one that was taken goes to {@code each}. */
    public void work(Iterable<Long> kept, LongConsumer each) {
        for (Long key : kept) asked.remove(key);
        for (int i = 0; i < AT_ONCE; i++) {
            Iterator<Long> next = asked.iterator();
            if (!next.hasNext()) return;
            Long key = next.next();
            asked.remove(key); // first: what follows may ask for the chunk again
            each.accept(key);
        }
    }

    /** From now to the end of {@code tick} the chunk counts as gone. */
    public void goes(long key, int tick) {
        if (goneIn != tick) gone.clear();
        goneIn = tick;
        gone.add(key);
    }

    /** A mod loads the chunk: it is not to be unloaded any more, and there again. Whether it counted as gone. */
    public boolean comes(long key) {
        asked.remove(key);
        return gone.remove(key);
    }

    public boolean isGone(long key, int tick) {
        return goneIn == tick && gone.contains(key);
    }

    public boolean anyGone(int tick) {
        return goneIn == tick && !gone.isEmpty();
    }
}
