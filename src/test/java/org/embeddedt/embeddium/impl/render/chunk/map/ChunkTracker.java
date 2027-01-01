package org.embeddedt.embeddium.impl.render.chunk.map;

import java.util.ArrayList;
import java.util.List;

/** Stand-in for Embeddium's class of this name (1.0.15): the calls the layer makes, written down. */
public class ChunkTracker {
    public final List<String> calls = new ArrayList<>();

    public void onChunkStatusAdded(int x, int z, int flags) {
        calls.add("added " + x + " " + z + " " + flags);
    }

    public void onChunkStatusRemoved(int x, int z, int flags) {
        calls.add("removed " + x + " " + z + " " + flags);
    }
}
