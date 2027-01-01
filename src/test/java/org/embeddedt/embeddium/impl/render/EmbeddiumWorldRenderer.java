package org.embeddedt.embeddium.impl.render;

import org.embeddedt.embeddium.impl.render.chunk.RenderSectionManager;

/** Stand-in for Embeddium's class of this name (1.0.15): the one renderer and its sections. */
public class EmbeddiumWorldRenderer {
    public static EmbeddiumWorldRenderer current;
    private final RenderSectionManager renderSectionManager;
    private org.embeddedt.embeddium.impl.render.viewport.Viewport currentViewport;

    public EmbeddiumWorldRenderer(RenderSectionManager sections) {
        renderSectionManager = sections;
    }

    public static EmbeddiumWorldRenderer instanceNullable() {
        return current;
    }

    public void scheduleRebuildForChunk(int x, int y, int z, boolean important) {
    }
}
