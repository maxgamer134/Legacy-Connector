package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A buffer source that batches must be flushed between a legacy renderer's blended and solid types, and only then. */
class DrawOrderTest {
    private static RenderType solid, picture, blended;

    @BeforeAll
    static void types() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        solid = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
        picture = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        blended = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
    }

    private static List<String> flushes(Object... typeAndBlend) {
        List<String> out = new ArrayList<>();
        MultiBufferSource.BufferSource source = MultiBufferSource.immediate(new ByteBufferBuilder(256));
        DrawOrder order = new DrawOrder();
        for (int i = 0; i < typeAndBlend.length; i += 2) {
            RenderType type = (RenderType) typeAndBlend[i];
            int at = i / 2;
            assertSame(type, order.next(type, (Boolean) typeAndBlend[i + 1], source, source, held -> {
                assertSame(source, held);
                out.add("before " + at);
            }));
        }
        order.end();
        return out;
    }

    @Test
    void aSolidPictureOverABlendedBackgroundIsDrawnAfterIt() {
        assertEquals(List.of("before 1"), flushes(blended, true, picture, false));
    }

    @Test
    void whatFollowsKeepsItsPlaceToo() {
        assertEquals(List.of("before 1", "before 2", "before 3"), flushes(blended, true, picture, false, blended, true, solid, false));
    }

    @Test
    void theSameTypeAgainIsNotFlushed() {
        assertEquals(List.of("before 1"), flushes(blended, true, picture, false, picture, false));
    }

    @Test
    void solidThenBlendedIsBatchedAsBefore() {
        assertEquals(List.of(), flushes(solid, false, picture, false, blended, true, net.minecraft.client.renderer.rendertype.RenderTypes.lightning(), true));
    }
}
