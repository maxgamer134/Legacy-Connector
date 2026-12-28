package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.LinkedHashMap;
import net.irisshaders.iris.layer.BufferSourceWrapper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.Test;

/** What is batched is drawn before a legacy state change, also by a source that keeps everything for one draw (Iris's, even without a shader pack). */
class PendingBatchBeforeStateTest {
    /** Like Iris's source: only the draw of everything draws. */
    private static final class KeepsAll extends MultiBufferSource.BufferSource {
        int draws;

        KeepsAll() {
            super(new ByteBufferBuilder(64), new LinkedHashMap<>());
        }

        @Override
        public void endBatch() {
            draws++;
        }

        @Override
        public void endLastBatch() {}

        @Override
        public void endBatch(RenderType type) {}
    }

    @Test
    void aSourceThatKeepsEverythingDrawsBeforeAChangeNoTypeCarries() {
        for (int part : new int[] {LegacyGlState.STENCIL, LegacyGlState.SCISSOR, LegacyGlState.POLYGON_OFFSET, LegacyGlState.LOGIC_OP, LegacyGlState.BLEND_EQUATION}) {
            KeepsAll source = new KeepsAll();
            RenderContext.drawBefore(source, part);
            assertEquals(1, source.draws, "part " + part);
            assertTrue(LegacyGlState.keptByRenderTypes(part), "part " + part);
        }
    }

    @Test
    void theSourceBehindTheWrapperOfAShaderPackIsFound() {
        KeepsAll source = new KeepsAll();
        assertSame(source, RenderContext.batched(source));
        assertSame(source, RenderContext.batched(new BufferSourceWrapper(source)));
        assertSame(source, RenderContext.batched(new BufferSourceWrapper(new BufferSourceWrapper(source))));
        MultiBufferSource other = type -> null;
        assertNull(RenderContext.batched(other));
        assertNull(RenderContext.batched(new BufferSourceWrapper(other)));
        assertNull(RenderContext.batched(null));
    }

    @Test
    void whatTheLayersTypesCarryLeavesItsBatchingAlone() {
        for (int part : new int[] {LegacyGlState.DEPTH_MASK, LegacyGlState.COLOR_MASK, LegacyGlState.CULL_FACE, LegacyGlState.FRONT_FACE}) {
            assertTrue(LegacyGlState.keptByRenderTypes(part), "part " + part);
            assertFalse(LegacyGlState.carriedByNoType(part), "part " + part);
        }
        for (int part : new int[] {LegacyGlState.DEPTH_TEST, LegacyGlState.BLEND, LegacyGlState.CULL, LegacyGlState.BLEND_FUNC, LegacyGlState.DEPTH_FUNC})
            assertFalse(LegacyGlState.keptByRenderTypes(part), "part " + part);
    }
}
