package examplemod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.PerspectiveDraw1122;

/**
 * Item models that draw while they are asked for their quads. 1.12.2's RenderItem.renderModel: begin(7, ITEM), getQuads for each side and for none, draw.
 * In a mod-like package, as the layer's own models are not treated so.
 */
class ItemModelThatDraws1122Test {
    private static Field thread;
    private static Object before;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        thread = RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        before = thread.get(null);
        thread.set(null, Thread.currentThread());
    }

    @AfterAll
    static void threadAsBefore() throws ReflectiveOperationException {
        thread.set(null, before);
    }

    @AfterEach
    void nothingStaysOpen() {
        Tessellator.mcc$reset();
    }

    /** A mod's model: what it does when it is asked. */
    static class Model implements IBakedModel {
        private final Consumer<BufferBuilder> asked;

        Model(Consumer<BufferBuilder> asked) {
            this.asked = asked;
        }

        @Override
        public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
            asked.accept(Tessellator.getInstance().getBuffer());
            return List.of();
        }

        @Override
        public boolean isAmbientOcclusion() {
            return true;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean isBuiltInRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return null;
        }
    }

    private static void askAll(IBakedModel model) {
        PerspectiveDraw1122.asked(model, () -> {
            for (EnumFacing side : EnumFacing.values()) model.getQuads(null, side, 0L);
            model.getQuads(null, null, 0L);
        });
    }

    private static boolean open() {
        return Tessellator.getInstance().getBuffer().isDrawing;
    }

    /** The guns: end what is open, draw, begin it again. */
    @Test
    void aModelEndsTheOpenDrawAndBeginsItAgain() {
        var drawn = new ArrayList<Integer>();
        askAll(new Model(buffer -> {
            Tessellator.getInstance().draw();
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
            buffer.pos(0, 0, 0).tex(0, 0).endVertex();
            drawn.add(buffer.getVertexCount());
            Tessellator.getInstance().draw();
            buffer.begin(7, DefaultVertexFormats.ITEM);
        }));
        assertEquals(List.of(1, 1, 1, 1, 1, 1, 1), drawn);
        assertFalse(open());
    }

    /** The open draw is in the item format, and stands as the model left it until all sides were asked. */
    @Test
    void whatIsAddedToTheOpenDrawStaysInIt() {
        var counts = new ArrayList<Integer>();
        askAll(new Model(buffer -> {
            assertEquals(DefaultVertexFormats.ITEM, buffer.getVertexFormat());
            buffer.addVertexData(new int[DefaultVertexFormats.ITEM.getIntegerSize()]);
            counts.add(buffer.getVertexCount());
        }));
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), counts);
        assertFalse(open());
        assertEquals(0, Tessellator.getInstance().getBuffer().getVertexCount(), "drawn, not left for the next one");
    }

    /** Forge's second way asked with the buffer closed: a model that only begins a draw of its own worked there. */
    @Test
    void aModelThatOnlyBeginsItsOwnDrawMay() {
        int[] asked = {0};
        askAll(new Model(buffer -> {
            if (asked[0]++ > 0) return;
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
            Tessellator.getInstance().draw();
        }));
        assertEquals(7, asked[0]);
        assertFalse(open());
    }

    /** Not over vertices that are in it, and not over a draw somebody began. */
    @Test
    void aBeginOverAnotherDrawStillFails() {
        assertThrows(IllegalStateException.class, () -> askAll(new Model(buffer -> {
            buffer.addVertexData(new int[DefaultVertexFormats.ITEM.getIntegerSize()]);
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
        })));
        assertFalse(open());
        assertThrows(IllegalStateException.class, () -> askAll(new Model(buffer -> {
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
        })));
        assertFalse(open());
    }

    /** A draw that was open before is its owner's. */
    @Test
    void aDrawThatWasOpenBeforeStays() {
        var buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(7, DefaultVertexFormats.ITEM);
        buffer.addVertexData(new int[DefaultVertexFormats.ITEM.getIntegerSize()]);
        askAll(new Model(b -> {}));
        assertEquals(1, buffer.getVertexCount());
        assertEquals(true, open());
    }
}
