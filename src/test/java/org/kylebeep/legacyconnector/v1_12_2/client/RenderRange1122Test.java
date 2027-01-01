package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 took one block more on every side of a marked range, not two. */
class RenderRange1122Test {
    private Object before;
    private Sections sections;
    private RenderGlobal renderer;

    private static final class Sections extends LevelRenderer {
        Set<String> marked;

        private Sections() {
            super(null, null, null, null);
        }

        @Override
        public void setSectionDirty(int x, int y, int z) {
            marked.add(x + " " + y + " " + z);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void client() throws ReflectiveOperationException {
        sections = Allocated.of(Sections.class);
        sections.marked = new TreeSet<>();
        Minecraft mc = Allocated.of(Minecraft.class);
        Allocated.set(mc, Minecraft.class, "levelRenderer", sections);
        Allocated.set(mc, Minecraft.class, "gameThread", Thread.currentThread());
        before = instance().get(null);
        instance().set(null, mc);
        renderer = Allocated.of(RenderGlobal.class);
    }

    @AfterEach
    void restore() throws ReflectiveOperationException {
        instance().set(null, before);
    }

    private static java.lang.reflect.Field instance() throws ReflectiveOperationException {
        var f = Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        return f;
    }

    @Test
    void aBlockOneAwayFromTheEdgeMarksItsOwnSection() {
        renderer.markBlockRangeForRenderUpdate(1, 1, 1, 14, 14, 14);
        assertEquals(Set.of("0 0 0"), sections.marked);
        sections.marked.clear();
        renderer.notifyBlockUpdate(null, new BlockPos(14, 1, 1), null, null, 3);
        assertEquals(Set.of("0 0 0"), sections.marked);
    }

    @Test
    void aBlockAtTheEdgeAlsoMarksTheNext() {
        renderer.markBlockRangeForRenderUpdate(15, 1, 1, 15, 1, 1);
        assertEquals(Set.of("0 0 0", "1 0 0"), sections.marked);
        sections.marked.clear();
        renderer.notifyBlockUpdate(null, new BlockPos(1, 0, 1), null, null, 3);
        assertEquals(Set.of("0 -1 0", "0 0 0"), sections.marked);
    }
}
