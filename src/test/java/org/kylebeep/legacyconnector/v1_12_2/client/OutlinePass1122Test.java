package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A glowing entity's second draw: the renderer knows it is for the outline, and what it draws goes there in its colour only. */
class OutlinePass1122Test {
    public static final class Any extends Render<Entity> {
        public Any() {
            super(null);
        }

        boolean outlines() {
            return renderOutlines;
        }

        @Override
        public ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    /** What reaches the outline: its type and the colour at that time. */
    private static final class Seen extends OutlineBufferSource {
        final List<String> drawn = new ArrayList<>();
        String colour;

        Seen() {
            super(MultiBufferSource.immediate(new ByteBufferBuilder(256)));
        }

        @Override
        public void setColor(int red, int green, int blue, int alpha) {
            colour = red + "," + green + "," + blue + "," + alpha;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            drawn.add((type.isOutline() ? "outline " : "picture ") + colour);
            return new OutlinePass1122.Shape(null, 0, false); // no picture without a graphics card
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void drawnInTheColourOfTheRenderer() throws Exception {
        var outline = new Seen();
        var renderer = Allocated.of(Any.class);
        var manager = Allocated.of(RenderManager.class);
        OutlinePass1122.draw(outline, 0x0000FF, manager, renderer, shape -> {
            assertEquals(true, renderer.outlines());
            shape.getBuffer(RenderType.entityCutoutNoCull(net.minecraft.resources.ResourceLocation.parse("a:b")));
            GlStateManager.enableOutlineMode(0x00FF00);
            shape.getBuffer(RenderType.lightning()).addVertex(0, 0, 0).setColor(1, 2, 3, 4); // has no outline of its own
            GlStateManager.disableOutlineMode();
            shape.getBuffer(RenderType.solid());
            shape.getBuffer(RenderType.lines()).addVertex(0, 0, 0).setColor(1, 2, 3, 4).setNormal(0, 1, 0);
        });
        assertEquals(List.of("outline 0,0,255,255", "outline 0,255,0,255", "outline 0,0,255,255"), outline.drawn, "never the picture, and no lines");
        assertEquals(false, renderer.outlines());
    }

    @Test
    void aFailedDrawLeavesNoOutlineBehind() throws Exception {
        var renderer = Allocated.of(Any.class);
        var manager = Allocated.of(RenderManager.class);
        assertThrows(IllegalStateException.class, () -> OutlinePass1122.draw(new Seen(), 0, manager, renderer, shape -> {
            throw new IllegalStateException();
        }));
        assertEquals(false, renderer.outlines());
    }

    @Test
    void theNormalDrawIsThePictureAlone() {
        var inner = MultiBufferSource.immediate(new ByteBufferBuilder(256));
        assertSame(inner, OutlinePass1122.picture(new OutlineBufferSource(inner)));
        assertSame(inner, OutlinePass1122.picture(inner));
    }
}
