package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * The icon an old item renderer draws in a slot through a pose stack of its own. The expected places are 1.16.5's: {@code ItemRenderer.renderGuiItem} put
 * translate(x, y, 100 + z), translate(8, 8, 0), scale(1, -1, 1), scale(16, 16, 16) into the model-view matrix, and every stack came after that.
 */
class SlotStacks1165Test {
    private static final Matrix4f NONE = new Matrix4f();
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new ByteBufferBuilder(256));

    /** The stack of {@code GuiGraphics.renderItem} for a slot at x, y. */
    private static PoseStack slotAt(int x, int y) {
        PoseStack pose = new PoseStack();
        pose.translate(x + 8, y + 8, 150);
        pose.scale(16.0F, -16.0F, 16.0F);
        return pose;
    }

    private static void near(Vector3f expected, Matrix4f modelView, PoseStack pose, Vector3f point) {
        Vector3f seen = modelView.transformPosition(pose.last().pose().transformPosition(new Vector3f(point)));
        assertTrue(seen.distance(expected) < 0.01F, seen + " for " + expected);
    }

    @Test
    void aStackOfItsOwnLandsInTheSlot() {
        PoseStack given = slotAt(100, 60), own = new PoseStack();
        int[] drawn = {0};
        SlotStacks1165.draw(given, BUFFERS, NONE, p -> {
            assertSame(given, p);
            SlotStacks1165.draw(own, BUFFERS, NONE, q -> {
                assertSame(own, q);
                near(new Vector3f(100, 76, 150), NONE, q, new Vector3f(-0.5F, -0.5F, 0)); // lower left corner of the slot
                near(new Vector3f(116, 60, 150), NONE, q, new Vector3f(0.5F, 0.5F, 0));
                Vector3f up = q.last().transformNormal(0, 1, 0, new Vector3f());
                assertEquals(-1.0F, up.y, 1.0E-5F, "lit like the slot's other items");
                drawn[0]++;
            });
            near(new Vector3f(), NONE, own, new Vector3f()); // taken back
        });
        assertEquals(1, drawn[0]);
        assertTrue(own.clear());
    }

    @Test
    void theStackItWasGivenStaysAsItIs() {
        PoseStack given = slotAt(100, 60);
        SlotStacks1165.draw(given, BUFFERS, NONE, p -> SlotStacks1165.draw(p, BUFFERS, NONE, q -> near(new Vector3f(108, 68, 150), NONE, q, new Vector3f())));
    }

    /** RenderSystem.translatef and scalef before the icon, as 1.16 mods moved and enlarged it: after the slot's place, before their stack. */
    @Test
    void whatTheRendererDidToTheModelViewComesInBetween() {
        Matrix4f before = new Matrix4f().translation(3, 5, 0);
        Matrix4f now = new Matrix4f(before).translate(0.25F, 0, 0).scale(2, 2, 2);
        PoseStack given = slotAt(100, 60), own = new PoseStack();
        own.translate(0.0F, 0.125F, 0.0F);
        Matrix4f original = new Matrix4f(before).mul(given.last().pose()).translate(0.25F, 0, 0).scale(2, 2, 2).translate(0, 0.125F, 0);
        SlotStacks1165.draw(given, BUFFERS, before, p -> SlotStacks1165.draw(own, BUFFERS, now, q -> {
            for (Vector3f point : new Vector3f[] {new Vector3f(), new Vector3f(0.5F, -0.5F, 0.25F)}) near(original.transformPosition(new Vector3f(point)), now, q, point);
        }));
    }

    /** An item inside the icon drawn by a renderer too: the stack that has the slot's place does not get it again, another new one does. */
    @Test
    void thePlaceIsAddedOnce() {
        PoseStack given = slotAt(100, 60), own = new PoseStack(), third = new PoseStack();
        Vector3f middle = new Vector3f(108, 68, 150);
        SlotStacks1165.draw(given, BUFFERS, NONE, p -> SlotStacks1165.draw(own, BUFFERS, NONE, q -> {
            SlotStacks1165.draw(q, BUFFERS, NONE, r -> near(middle, NONE, r, new Vector3f()));
            SlotStacks1165.draw(third, BUFFERS, NONE, r -> near(middle, NONE, r, new Vector3f()));
        }));
    }

    @Test
    void verticesAModCollectsForItselfKeepItsStack() {
        PoseStack own = new PoseStack();
        MultiBufferSource collector = type -> null;
        SlotStacks1165.draw(slotAt(100, 60), BUFFERS, NONE, p -> SlotStacks1165.draw(own, collector, NONE, q -> near(new Vector3f(), NONE, q, new Vector3f())));
    }

    @Test
    void aFailedDrawLeavesNoSlotBehind() {
        PoseStack own = new PoseStack();
        assertThrows(IllegalStateException.class, () -> SlotStacks1165.draw(slotAt(100, 60), BUFFERS, NONE, p -> SlotStacks1165.draw(own, BUFFERS, NONE, q -> {
            throw new IllegalStateException("mod");
        })));
        assertTrue(own.clear());
        SlotStacks1165.draw(own, BUFFERS, NONE, p -> near(new Vector3f(), NONE, p, new Vector3f()));
    }

    @Test
    void theVersionsThatPlacedSlotsByTheMatrix() {
        for (String v : new String[] {"1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.2", "1.19.2"}) assertTrue(SlotStacks1165.placedByMatrix(v), v);
        for (String v : new String[] {"1.13.2", "1.14.4", "1.20.1"}) assertFalse(SlotStacks1165.placedByMatrix(v), v);
    }
}
