package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import org.embeddedt.embeddium.impl.render.chunk.map.ChunkTrackerHolder;
import org.junit.jupiter.api.Test;

class SodiumWorldRenderer02Test {
    /** A mod that loads chunks itself tells the old renderer; with Embeddium installed its tracker has to hear it. */
    @Test
    void chunksReachEmbeddiumsTracker() throws Exception {
        var made = SodiumWorldRenderer02.class.getDeclaredConstructor(ClientLevel.class);
        made.setAccessible(true);
        SodiumWorldRenderer02 renderer = made.newInstance((ClientLevel) null);
        ChunkTrackerHolder.TRACKER.calls.clear();
        renderer.onChunkAdded(4, -7);
        renderer.onChunkRemoved(4, -7);
        assertEquals(List.of("added 4 -7 3", "removed 4 -7 3"), ChunkTrackerHolder.TRACKER.calls);
    }
}
