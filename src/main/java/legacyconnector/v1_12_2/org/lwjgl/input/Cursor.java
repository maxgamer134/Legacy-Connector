package legacyconnector.v1_12_2.org.lwjgl.input;

import java.nio.IntBuffer;
import legacyconnector.v1_12_2.org.lwjgl.LWJGLException;

/** LWJGL 2's native mouse cursor for 1.12.2 mods: the 1.7.10 shim's, which the game's window shows (see {@link Mouse#setNativeCursor}). */
public class Cursor extends legacyconnector.v1_7_10.org.lwjgl.input.Cursor {
    public Cursor(int width, int height, int xHotspot, int yHotspot, int numImages, IntBuffer images, IntBuffer delays)
            throws LWJGLException, legacyconnector.v1_7_10.org.lwjgl.LWJGLException {
        super(mcc$checked(width, height, numImages, images), height, xHotspot, yHotspot, numImages, images, delays);
    }

    /** What the other constructor refuses, as the exception 1.12.2 mods catch. */
    private static int mcc$checked(int width, int height, int numImages, IntBuffer images) throws LWJGLException {
        if (width <= 0 || height <= 0 || numImages <= 0 || images == null) throw new LWJGLException("Invalid cursor size or images");
        if (images.remaining() < width * height) throw new LWJGLException("Not enough cursor image data: " + images.remaining() + " < " + width * height);
        return width;
    }
}
