package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Fixed-function item lighting switches. The modern pipeline lights items and entities in its shaders: these keep the emulated lighting flag,
 * and in slots and screens the directions of the old lights, which the vertices drawn there are lit by.
 */
public class RenderHelper {
    public static void enableStandardItemLighting() {
        RenderContext.standardLights(false);
    }

    public static void disableStandardItemLighting() {
        RenderContext.setLighting(false);
    }

    public static void enableGUIStandardItemLighting() {
        RenderContext.standardLights(true);
    }

    private static final java.nio.FloatBuffer colorBuffer = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();

    /** Four numbers in the one buffer the lights are set from. */
    private static java.nio.FloatBuffer setColorBuffer(float x, float y, float z, float w) {
        colorBuffer.clear();
        colorBuffer.put(x).put(y).put(z).put(w);
        colorBuffer.flip();
        return colorBuffer;
    }
}
