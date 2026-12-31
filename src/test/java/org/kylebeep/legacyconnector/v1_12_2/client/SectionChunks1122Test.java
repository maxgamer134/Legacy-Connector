package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The render chunks mods meet when another renderer keeps the sections: the compile hooks and a mod that asks by position get the same object. */
class SectionChunks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private final List<String> asked = new ArrayList<>();
    private final SectionChunks1122 chunks = new SectionChunks1122((x, y, z) -> asked.add(x + " " + y + " " + z));
    private final Object level = new Object();

    private RenderChunk at(Object level, int x, int y, int z) {
        return chunks.at(level, null, null, x, y, z, 0, 0, 2, 4);
    }

    @Test
    void aPlaceKeepsItsChunk() {
        RenderChunk chunk = at(level, 1, -2, 3);
        assertSame(chunk, at(level, 1, -2, 3));
        assertNotSame(chunk, at(level, 1, -1, 3));
        assertEquals("16 -32 48", chunk.getPosition().getX() + " " + chunk.getPosition().getY() + " " + chunk.getPosition().getZ());
        chunk.setPosition(0, 0, 0);
        assertEquals(16, chunk.getPosition().getX(), "the renderer places its sections");
        assertNotSame(chunk, at(new Object(), 1, -2, 3), "another level has chunks of its own");
        assertEquals(1, chunks.size());
    }

    @Test
    void aMarkedChunkIsCompiledAgain() {
        RenderChunk chunk = at(level, 1, 2, 3);
        assertTrue(chunk.needsUpdate(), "never compiled");
        chunk.clearNeedsUpdate();
        assertFalse(chunk.needsUpdate());
        chunk.setNeedsUpdate(false);
        assertEquals(List.of("1 2 3"), asked);
        assertTrue(chunk.needsUpdate());
        chunk.clearNeedsUpdate();
        chunks.marked(1, 2, 3, true);
        chunks.marked(9, 9, 9, true);
        assertTrue(chunk.needsUpdate() && chunk.needsImmediateUpdate(), "the game marked it");
        assertEquals(1, asked.size(), "what the game marked is not asked for again");
        CompiledChunk compiled = new CompiledChunk();
        chunk.mcc$compiled(compiled);
        assertSame(compiled, chunk.getCompiledChunk());
    }

    @Test
    void chunksOutOfReachGo() {
        RenderChunk near = at(level, 0, 0, 0);
        for (int x = 3; x < 103; x++) at(level, x, 0, 0);
        assertTrue(chunks.size() <= 101, "five by five places of four: " + chunks.size());
        assertSame(near, at(level, 0, 0, 0));
    }
}
