package org.embeddedt.embeddium.impl.render.chunk.map;

import net.minecraft.client.multiplayer.ClientLevel;

/** Stand-in for Embeddium's interface of this name (1.0.15); one tracker for every level. */
public interface ChunkTrackerHolder {
    ChunkTracker TRACKER = new ChunkTracker();

    static ChunkTracker get(ClientLevel level) {
        return TRACKER;
    }
}
