package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Events Forge 25 (1.13.2) had as a class and never posted, so no handler of a 1.13.2 mod was written against a real one. {@code ChunkDataEvent.Load}: the one
 * method that posts it, {@code ChunkIOProvider.syncCallback}, only runs its callbacks in the released 25.0.223, the post is commented out. Forge 28 posts it again,
 * for half made chunks too, whose level is null; a handler that never ran stopped there.
 */
public final class UnpostedEvents1132 {
    private UnpostedEvents1132() {}

    /** Whether the listener's class is a 1.13.2 mod's and Forge 25 never posted the event. */
    public static boolean never(Class<?> listener, Class<?> event) {
        return neverPosted(event) && "1.13.2".equals(LegacyCallers.writtenFor(listener));
    }

    static boolean neverPosted(Class<?> event) {
        return event == ChunkDataEvent.Load.class;
    }
}
