package legacyconnector.v1_12_2.net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormatElement;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** Forge's drawing hooks: the bed camera, the vertex arrays of a format, a quad's colour and lit items. */
class ForgeHooksClientDrawAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static List<?> recorded(Runnable drawn) throws Exception {
        var start = RenderTrace.class.getDeclaredMethod("start");
        var stop = RenderTrace.class.getDeclaredMethod("stop");
        start.setAccessible(true);
        stop.setAccessible(true);
        start.invoke(null);
        List<?> ops;
        try {
            drawn.run();
        } finally {
            ops = (List<?>) stop.invoke(null);
        }
        return ops;
    }

    /** Turns by the bed's horizontal index times 90 degrees about the Y axis; nothing for another block. */
    @Test
    void theCameraTurnsWithTheBed() throws Exception {
        var bed = new Block(Material.ROCK) {
            @Override public boolean isBed(IBlockState state, IBlockAccess world, BlockPos pos, Entity player) {
                return true;
            }

            @Override public EnumFacing getBedDirection(IBlockState state, IBlockAccess world, BlockPos pos) {
                return EnumFacing.EAST;
            }
        };
        var other = new Block(Material.ROCK) {
            @Override public boolean isBed(IBlockState state, IBlockAccess world, BlockPos pos, Entity player) {
                return false;
            }
        };

        var turned = recorded(() -> ForgeHooksClient.orientBedCamera(null, BlockPos.ORIGIN, bed.getDefaultState(), null));
        var still = recorded(() -> ForgeHooksClient.orientBedCamera(null, BlockPos.ORIGIN, other.getDefaultState(), null));

        assertEquals(1, turned.size());
        var op = (RenderTrace.Op) turned.get(0);
        assertEquals("GSM.rotate", op.name());
        assertEquals(270.0F, ((Number) op.args()[0]).floatValue());
        assertEquals(0.0F, ((Number) op.args()[1]).floatValue());
        assertEquals(1.0F, ((Number) op.args()[2]).floatValue());
        assertEquals(0.0F, ((Number) op.args()[3]).floatValue());
        assertTrue(still.isEmpty());
    }

    /** Two vertices in the item format: position, colour, texture coordinates, normal. */
    private static ByteBuffer vertices() {
        var data = ByteBuffer.allocateDirect(56).order(ByteOrder.nativeOrder());
        for (int vertex = 0; vertex < 2; vertex++) {
            int at = vertex * 28;
            data.putFloat(at, 1.0F + vertex).putFloat(at + 4, 2.0F + vertex).putFloat(at + 8, 3.0F + vertex);
            data.put(at + 12, (byte) 255).put(at + 13, (byte) 0).put(at + 14, (byte) 51).put(at + 15, (byte) 255);
            data.putFloat(at + 16, 0.25F).putFloat(at + 20, 0.5F + vertex);
            data.put(at + 24, (byte) 127).put(at + 25, (byte) 0).put(at + 26, (byte) -127);
        }
        return data;
    }

    private static void each(boolean on, ByteBuffer data) {
        VertexFormat format = DefaultVertexFormats.ITEM;
        for (int i = 0; i < format.getElementCount(); i++) {
            var usage = format.getElement(i).getUsage();
            if (usage == VertexFormatElement.EnumUsage.PADDING) continue;
            if (on) ForgeHooksClient.preDraw(usage, format, i, 28, data);
            else ForgeHooksClient.postDraw(usage, format, i, 28, data);
        }
    }

    @Test
    void preDrawPointsEachArrayAtItsElement() {
        try {
            each(true, vertices());
            assertEquals(3, ClientArrays.arraySize(ClientArrays.VERTEX_ARRAY));
            assertEquals(2.0F, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, 1, 0));
            assertEquals(4.0F, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, 1, 2));
            assertEquals(1.0F, ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, 1, 0));
            assertEquals(0.2F, ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, 1, 2), 1.0e-6F);
            assertEquals(1.5F, ClientArrays.arrayValue(ClientArrays.TEXTURE_COORD_ARRAY, 1, 1));
            assertEquals(1.0F, ClientArrays.arrayValue(ClientArrays.NORMAL_ARRAY, 1, 0), 1.0e-6F);
        } finally {
            each(false, vertices());
        }
    }

    @Test
    void postDrawSwitchesTheArraysOff() {
        var data = vertices();
        each(true, data);
        assertTrue(ClientArrays.hasArray(ClientArrays.VERTEX_ARRAY));
        each(false, data);
        assertFalse(ClientArrays.hasArray(ClientArrays.VERTEX_ARRAY));
        assertFalse(ClientArrays.hasArray(ClientArrays.COLOR_ARRAY));
        assertFalse(ClientArrays.hasArray(ClientArrays.TEXTURE_COORD_ARRAY));
        assertFalse(ClientArrays.hasArray(ClientArrays.NORMAL_ARRAY));
    }

    /** Each channel of the vertex's own colour times the ARGB colour, over 255, cut off. */
    @Test
    void theQuadsColourIsMultipliedByTheTint() {
        var data = new int[28];
        data[3] = 0xFFFFFFFF;
        data[10] = 0x80808080;
        data[17] = 0;
        data[24] = 0x000000FF;
        var quad = new BakedQuad(data, -1, EnumFacing.UP, null);
        var buffer = new BufferBuilder(256);
        buffer.begin(7, DefaultVertexFormats.ITEM);
        buffer.addVertexData(data);

        ForgeHooksClient.putQuadColor(buffer, quad, 0x80FF8040);

        var written = buffer.getByteBuffer().duplicate().order(ByteOrder.nativeOrder());
        boolean little = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
        int[] rgba = {rgba(255, 128, 64, 128), rgba(128, 64, 32, 64), 0, rgba(255, 0, 0, 0)};
        for (int i = 0; i < 4; i++) {
            int expected = little ? Integer.reverseBytes(rgba[i]) : rgba[i];
            assertEquals(expected, written.getInt(i * 28 + 12), "vertex " + i);
        }
    }

    private static int rgba(int r, int g, int b, int a) {
        return r << 24 | g << 16 | b << 8 | a;
    }

    /** Notes each run: its size, whether lighting is on and the block light while it is drawn. */
    private static final class Recorder extends RenderItem {
        List<List<Object>> runs;

        Recorder() {
            super(null, null, null);
        }

        @Override public void renderQuads(BufferBuilder renderer, List<BakedQuad> quads, int color, ItemStack stack) {
            runs.add(List.of(quads.size(), GlStateManager.lightingState.currentState, OpenGlHelper.lastBrightnessX));
        }
    }

    private static IBakedModel holding(List<BakedQuad> unculled) {
        return new IBakedModel() {
            @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
                return side == null ? unculled : List.of();
            }

            @Override public boolean isAmbientOcclusion() {
                return false;
            }

            @Override public boolean isGui3d() {
                return false;
            }

            @Override public boolean isBuiltInRenderer() {
                return false;
            }

            @Override public TextureAtlasSprite getParticleTexture() {
                return null;
            }
        };
    }

    private static Recorder recorder() throws Exception {
        var recorder = Allocated.of(Recorder.class);
        recorder.runs = new ArrayList<>();
        return recorder;
    }

    @Test
    void anUnshadedQuadIsDrawnAsARunOfItsOwnWithoutLighting() throws Exception {
        var shaded = new BakedQuad(new int[28], -1, EnumFacing.UP, null);
        var unshaded = new BakedQuad(new int[28], -1, EnumFacing.UP, null, false, DefaultVertexFormats.ITEM);
        var recorder = recorder();
        float before = OpenGlHelper.lastBrightnessX;
        GlStateManager.enableLighting();
        try {
            OpenGlHelper.lastBrightnessX = 32.0F;
            ForgeHooksClient.renderLitItem(recorder, holding(List.of(shaded, unshaded)), -1, ItemStack.EMPTY);

            assertEquals(List.of(List.of(1, true, 32.0F), List.of(1, false, 32.0F)), recorder.runs);
            assertTrue(GlStateManager.lightingState.currentState);
        } finally {
            OpenGlHelper.lastBrightnessX = before;
            GlStateManager.disableLighting();
            RenderContext.setForcedLight(-1);
        }
    }

    /** A quad with its own lightmap coordinates raises the light for its run; the caller's light is put back. */
    @Test
    void aQuadWithItsOwnLightIsDrawnWithIt() throws Exception {
        var plain = new BakedQuad(new int[28], -1, EnumFacing.UP, null);
        var data = new int[28];
        for (int vertex = 0; vertex < 4; vertex++) data[vertex * 7 + 6] = 0x00F0;
        var lit = new BakedQuad(data, -1, EnumFacing.UP, null, true, DefaultVertexFormats.BLOCK);
        var recorder = recorder();
        float before = OpenGlHelper.lastBrightnessX;
        try {
            OpenGlHelper.lastBrightnessX = 32.0F;
            ForgeHooksClient.renderLitItem(recorder, holding(List.of(plain, lit)), -1, ItemStack.EMPTY);

            assertEquals(2, recorder.runs.size());
            assertEquals(32.0F, recorder.runs.get(0).get(2));
            assertEquals(240.0F, recorder.runs.get(1).get(2));
            assertEquals(32.0F, OpenGlHelper.lastBrightnessX);
        } finally {
            OpenGlHelper.lastBrightnessX = before;
            GlStateManager.disableLighting();
            RenderContext.setForcedLight(-1);
        }
    }
}
