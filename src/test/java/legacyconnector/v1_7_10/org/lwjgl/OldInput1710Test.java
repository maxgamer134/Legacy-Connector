package legacyconnector.v1_7_10.org.lwjgl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import legacyconnector.v1_7_10.org.lwjgl.input.Cursor;
import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;
import legacyconnector.v1_7_10.org.lwjgl.opengl.Display;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.glsl.LegacyFixedState;

/** LWJGL 2 calls that keep state on our side, so no window is needed. */
class OldInput1710Test {
    /** A game that never runs what is handed to its thread: the window calls would need a window. */
    private static final class Elsewhere extends net.minecraft.client.Minecraft {
        Elsewhere() {
            super(null);
        }

        @Override
        public boolean isSameThread() {
            return false;
        }

        @Override
        public void execute(Runnable task) {
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object read(Object of, String name) throws ReflectiveOperationException {
        var f = Cursor.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    private static Cursor cursor() throws LWJGLException {
        // two by two, bottom row first
        var image = IntBuffer.wrap(new int[] {0xFF000001, 0xFF000002, 0xFF000003, 0xFF000004});
        return new Cursor(2, 2, 1, 0, 1, image, null);
    }

    /** LWJGL 2 counts rows and the hotspot from the bottom. */
    @Test
    void aCursorImageAndHotspotAreTurnedUpright() throws Exception {
        Cursor made = cursor();
        assertEquals(1, read(made, "xHotspot"));
        assertEquals(1, read(made, "yHotspot"));
        byte[] rgba = (byte[]) read(made, "rgba");
        assertArrayEquals(new byte[] {0, 0, 3, -1}, java.util.Arrays.copyOf(rgba, 4));
    }

    @Test
    void aCursorWithTooFewPixelsIsRefused() {
        assertThrows(Exception.class, () -> new Cursor(4, 4, 0, 0, 1, IntBuffer.allocate(3), null));
    }

    @Test
    void theCursorShownIsReturnedByTheNextCallAndDestroyingItBringsBackTheArrow() throws Exception {
        var before = net.minecraft.client.Minecraft.getInstance();
        var field = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, Allocated.of(Elsewhere.class));
        try {
            Mouse.setNativeCursor(null);
            Cursor first = cursor();
            Cursor second = cursor();
            assertNull(Mouse.setNativeCursor(first));
            assertSame(first, Mouse.setNativeCursor(second));
            assertSame(second, Mouse.getNativeCursor());
            first.destroy();
            assertSame(second, Mouse.getNativeCursor(), "another cursor stays");
            second.destroy();
            assertNull(Mouse.getNativeCursor());
        } finally {
            Mouse.setNativeCursor(null);
            field.set(null, before);
        }
    }

    @Test
    void theWindowIsADrawable() {
        assertNotNull(Display.getDrawable());
        assertSame(Display.getDrawable(), Display.getDrawable());
    }

    @Test
    void moreIndicesThanTheBufferHasAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> GL11.glDrawElements(4, 6, 0x1401, ByteBuffer.allocateDirect(2)));
    }

    @Test
    void aLightIsReadBackFromTheBuffersPosition() {
        GL11.glLight(0x4007, 0x1201, FloatBuffer.wrap(new float[] {0.1F, 0.2F, 0.3F, 0.4F}));
        FloatBuffer out = FloatBuffer.allocate(8);
        out.position(2);
        GL11.glGetLight(0x4007, 0x1201, out);
        assertEquals(2, out.position());
        assertEquals(0.1F, out.get(2));
        assertEquals(0.4F, out.get(5));
    }

    /** Integer colours span the whole int range; other values are taken as they are. */
    @Test
    void integerLightValuesAreScaledOnlyForColours() {
        GL11.glLight(0x4007, 0x1201, IntBuffer.wrap(new int[] {Integer.MAX_VALUE, 0, Integer.MAX_VALUE, Integer.MAX_VALUE}));
        assertArrayEquals(new float[] {1, 0, 1, 1}, LegacyFixedState.current().light(0x4007, 0x1201));
        GL11.glLight(0x4007, 0x1208, IntBuffer.wrap(new int[] {3, 0, 0, 0}));
        assertArrayEquals(new float[] {3}, LegacyFixedState.current().light(0x4007, 0x1208));
    }

    private static float[] modelAmbient() {
        float[][] found = new float[1][];
        LegacyFixedState.current().forEachUniform((name, value) -> {
            if (name.equals("lc_LightModel.ambient")) found[0] = value.clone();
        });
        return found[0];
    }

    @Test
    void theModelsAmbientColourCanBeGivenAsIntegers() {
        float[] old = modelAmbient();
        try {
            GL11.glLightModel(0x0B53, IntBuffer.wrap(new int[] {0, Integer.MAX_VALUE, 0, Integer.MAX_VALUE}));
            assertArrayEquals(new float[] {0, 1, 0, 1}, modelAmbient());
        } finally {
            GL11.glLightModel(0x0B53, FloatBuffer.wrap(old));
        }
    }
}
