package org.kylebeep.legacyconnector.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.function.IntSupplier;
import org.embeddedt.embeddium.impl.gl.device.RenderDevice;
import org.embeddedt.embeddium.impl.render.EmbeddiumWorldRenderer;
import org.embeddedt.embeddium.impl.render.chunk.RenderSectionManager;
import org.embeddedt.embeddium.impl.render.viewport.Viewport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A second world view's section search in Embeddium, over stand-ins with its member shapes. */
class SectionSearchTest {
    /** The level renderer with the counter Embeddium's mixin adds. */
    private static class Level {
        private int frame = 7;
    }

    private final Level level = new Level();
    private final RenderSectionManager sections = new RenderSectionManager();

    @AfterEach
    void reset() {
        EmbeddiumWorldRenderer.current = null;
    }

    private SectionSearch search() throws ReflectiveOperationException {
        return SectionSearch.of(SectionSearch.EMBEDDIUM, getClass().getClassLoader(), SectionSearch.frames(Level.class, () -> level));
    }

    @Test
    void everySearchTakesAFrameNumberOfItsOwn() throws ReflectiveOperationException {
        SectionSearch search = search();
        search.search(sections, null, new Viewport(), true);
        search.search(sections, null, new Viewport(), false);
        assertEquals(List.of("update 7 false", "updateChunks false", "update 8 false"), sections.calls);
        assertEquals(9, level.frame, "the next frame goes on after them");
        assertFalse(RenderDevice.ACTIVE[0]);
    }

    @Test
    void aFailedSearchLeavesTheDevice() throws ReflectiveOperationException {
        SectionSearch search = search();
        sections.fails = true;
        assertThrows(ReflectiveOperationException.class, () -> search.search(sections, null, new Viewport(), true));
        assertFalse(RenderDevice.ACTIVE[0]);
    }

    @Test
    void theSectionsAreTheRunningRenderers() throws ReflectiveOperationException {
        SectionSearch search = search();
        assertNull(search.manager());
        EmbeddiumWorldRenderer.current = new EmbeddiumWorldRenderer(sections);
        assertSame(sections, search.manager());
        search.markDirty(sections);
        assertEquals(List.of("dirty"), sections.calls);
        assertNotNull(search.needsUpdate);
        assertNull(search.sectionAt, "a member the renderer lacks is only missed where it is asked for");
    }

    @Test
    void blockEntitiesAreCheckedAgainstTheSearchedViewUntilTheOldOneIsPutBack() throws ReflectiveOperationException {
        SectionSearch search = search();
        EmbeddiumWorldRenderer.current = new EmbeddiumWorldRenderer(sections);
        Viewport players = new Viewport(), camera = new Viewport();
        search.search(sections, null, players, false);
        assertSame(players, search.view());
        Object before = search.view();
        search.search(sections, null, camera, true);
        assertSame(camera, search.view(), "a chest only the second camera sees is drawn");
        search.view(before);
        assertSame(players, search.view());
    }

    @Test
    void aCounterOfAnotherKindIsRefused() {
        class Other {
            long frame;
        }
        assertThrows(NoSuchFieldException.class, () -> {
            IntSupplier none = SectionSearch.frames(Other.class, () -> null);
        });
    }
}
