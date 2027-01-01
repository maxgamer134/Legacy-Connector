package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The chunks whose legacy load event went out before the modern one. 1.7.10 and 1.12.2 loaded a chunk and then populated it, so a mod had the chunk in its
 * own storage when something was built there; the modern game posts the event when the chunk is all done. So the event goes out before a chunk or a
 * neighbour of it is populated, and the modern one is not passed on a second time.
 *
 * <p>It is due again when a mod can have missed something between the two:
 * <ul>
 * <li>a generator asked for the chunk and was told that it is not loaded ({@link #refused}): a mod then keeps what it has for the chunk until the chunk's
 * load event (the Betweenlands links the chunks of a building to the building's data this way);
 * <li>the half made chunk was put on disk and read again ({@link #forget}): the mod dropped what it kept for the chunk at the save.
 * </ul>
 */
public final class EarlyChunkLoads {
    /** Weak keys: levels. */
    private final Map<Object, Set<Long>> posted = Collections.synchronizedMap(new WeakHashMap<>());
    /** The unfinished chunks the mods know, also when their load event is due again: they are told when one goes ({@link #gone}). */
    private final Map<Object, Set<Long>> known = Collections.synchronizedMap(new WeakHashMap<>());

    /** Whether the event is to be posted now; it counts as posted from then on. */
    public boolean post(Object level, long pos) {
        know(level, pos);
        return posted.computeIfAbsent(level, k -> ConcurrentHashMap.newKeySet()).add(pos);
    }

    /** The mods got what they had saved with this chunk. */
    public void know(Object level, long pos) {
        known.computeIfAbsent(level, k -> ConcurrentHashMap.newKeySet()).add(pos);
    }

    /** The chunk goes without ever having been in the world: whether the mods know it. Its next life starts anew. */
    public boolean gone(Object level, long pos) {
        remove(posted, level, pos);
        return remove(known, level, pos);
    }

    /** At the modern event or the chunk's end: whether the event was posted already. The chunk's next life starts anew. */
    public boolean consume(Object level, long pos) {
        remove(known, level, pos);
        return remove(posted, level, pos);
    }

    private static boolean remove(Map<Object, Set<Long>> from, Object level, long pos) {
        Set<Long> set = from.get(level);
        return set != null && set.remove(pos);
    }

    /** The chunk was read from disk: its load event is due. */
    public void forget(Object level, long pos) {
        consume(level, pos);
    }

    /** A generator was told the chunk is not loaded: its load event is still to come for the mods. */
    public void refused(Object level, long pos) {
        remove(posted, level, pos);
    }
}
