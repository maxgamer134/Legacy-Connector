package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.renderer.MultiBufferSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.RenderAudit;

/** A renderer that only has the game draw an item is no renderer that drew nothing. */
class DrawCountTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class HasTheGameDraw {}

    static class DrawsNothing {}

    private static long empty(Class<?> renderer) {
        return Degraded.snapshotCounts().entrySet().stream().filter(e -> e.getKey().contains(renderer.getName() + " drew nothing")).mapToLong(e -> e.getValue()).sum();
    }

    private static void sample(Class<?> renderer, Runnable draw) {
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), (MultiBufferSource) type -> null, 0, 0);
        try {
            long quads = RenderContext.quadCount(), draws = RenderContext.drawCount();
            draw.run();
            assertEquals(quads, RenderContext.quadCount(), "no quad of the layer's own");
            RenderAudit.sampled("item", renderer, RenderContext.quadCount() - quads, RenderContext.drawCount() - draws, null);
        } finally {
            RenderContext.end();
        }
    }

    @Test
    void whatTheGameDrewCounts() {
        sample(HasTheGameDraw.class, () -> RenderContext.buffers());
        sample(DrawsNothing.class, () -> {});
        assertEquals(0, empty(HasTheGameDraw.class));
        assertEquals(1, empty(DrawsNothing.class));
    }
}
