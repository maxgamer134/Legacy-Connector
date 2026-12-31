package legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays;

/** Forge 1.12.2: preDraw points the element's client array into the buffer and switches it on, postDraw switches it off. */
class ElementArrays1122Test {
    private static final VertexFormat FORMAT = DefaultVertexFormats.POSITION_TEX_COLOR;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void off() {
        ClientArrays.enable(ClientArrays.VERTEX_ARRAY, false);
        ClientArrays.enable(ClientArrays.TEXTURE_COORD_ARRAY, false);
        ClientArrays.enable(ClientArrays.COLOR_ARRAY, false);
    }

    /** Two vertices of position (3 floats), texture (2 floats), colour (4 bytes). */
    private static ByteBuffer vertices() {
        ByteBuffer buffer = ByteBuffer.allocateDirect(48).order(ByteOrder.nativeOrder());
        for (int v = 0; v < 2; v++) {
            buffer.putFloat(v + 1).putFloat(v + 2).putFloat(v + 3);
            buffer.putFloat(0.25F + v * 0.5F).putFloat(0.5F);
            buffer.putInt(-1);
        }
        buffer.flip();
        return buffer;
    }

    @Test
    void preDrawPointsAndSwitchesOnTheElementsArray() {
        ByteBuffer buffer = vertices();
        VertexFormatElement.EnumUsage.POSITION.preDraw(FORMAT, 0, 24, buffer);
        assertTrue(ClientArrays.hasArray(ClientArrays.VERTEX_ARRAY));
        assertEquals(3, ClientArrays.arraySize(ClientArrays.VERTEX_ARRAY));
        assertEquals(2.0F, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, 1, 0));
        VertexFormatElement.EnumUsage.UV.preDraw(FORMAT, 1, 24, buffer);
        assertEquals(12, buffer.position());
        assertEquals(0.75F, ClientArrays.arrayValue(ClientArrays.TEXTURE_COORD_ARRAY, 1, 0));
        VertexFormatElement.EnumUsage.COLOR.preDraw(FORMAT, 2, 24, buffer);
        assertEquals(20, buffer.position());
        assertTrue(ClientArrays.hasArray(ClientArrays.COLOR_ARRAY));
        assertEquals(4, ClientArrays.arraySize(ClientArrays.COLOR_ARRAY));
    }

    @Test
    void postDrawSwitchesTheElementsArrayOff() {
        ByteBuffer buffer = vertices();
        VertexFormatElement.EnumUsage[] usages = {VertexFormatElement.EnumUsage.POSITION, VertexFormatElement.EnumUsage.UV, VertexFormatElement.EnumUsage.COLOR};
        int[] arrays = {ClientArrays.VERTEX_ARRAY, ClientArrays.TEXTURE_COORD_ARRAY, ClientArrays.COLOR_ARRAY};
        for (int i = 0; i < 3; i++) {
            usages[i].preDraw(FORMAT, i, 24, buffer);
            assertTrue(ClientArrays.hasArray(arrays[i]));
            usages[i].postDraw(FORMAT, i, 24, buffer);
            assertFalse(ClientArrays.hasArray(arrays[i]));
        }
    }
}
