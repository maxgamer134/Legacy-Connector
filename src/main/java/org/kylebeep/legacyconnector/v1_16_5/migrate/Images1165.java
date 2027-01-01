package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.stb.STBImage;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** 1.16 image, texture and window members 1.17+ removed (round 10, blaze3d rows), as 1.16 implemented them. */
public final class Images1165 {
    private Images1165() {}

    /** 1.16 {@code TextureUtil.readResourceAsString(in)}: the stream's bytes as ASCII text, null when it cannot be read. */
    public static String readResourceAsString(InputStream in) {
        try {
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            return null;
        }
    }

    /** 1.16 {@code NativeImage.fromBase64(text)}: the PNG the Base64 text (line breaks ignored) encodes. */
    public static NativeImage fromBase64(String text) throws IOException {
        return NativeImage.read(Base64.getDecoder().decode(text.replace("\n", "").getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 1.16 {@code NativeImage.copyFromFont(font, glyph, width, height, scaleX, scaleY, shiftX, shiftY, x, y)}: rasterizes a TrueType glyph with
     * stb_truetype into a one-component image at (x, y), as 1.16's font renderer did (1.21 rasterizes with FreeType; stb is still shipped).
     */
    public static void copyFromFont(NativeImage image, STBTTFontinfo font, int glyph, int width, int height, float scaleX, float scaleY, float shiftX,
            float shiftY, int x, int y) {
        if (x < 0 || x + width > image.getWidth() || y < 0 || y + height > image.getHeight()) {
            throw new IllegalArgumentException(String.format(java.util.Locale.ROOT, "Out of bounds: start: (%s, %s) (size: %sx%s); size: %sx%s", x, y,
                    width, height, image.getWidth(), image.getHeight()));
        }
        if (image.format().components() != 1) throw new IllegalArgumentException("Can only write fonts into 1-component images.");
        STBTruetype.nstbtt_MakeGlyphBitmapSubpixel(font.address(), image.pixels + (long) x + (long) y * image.getWidth(), width, height, image.getWidth(),
                scaleX, scaleY, shiftX, shiftY, glyph);
    }

    /**
     * 1.16 {@code Window.setIcon(icon16, icon32)}: the window's two icon sizes from PNG streams (1.21 reads them from the vanilla pack). macOS takes
     * no window icon from GLFW; the call does nothing there, as 1.21's does.
     */
    public static void setIcon(Window window, InputStream icon16, InputStream icon32) {
        if (Util.getPlatform() == Util.OS.OSX) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (icon16 == null) throw new FileNotFoundException("icons/icon_16x16.png");
            if (icon32 == null) throw new FileNotFoundException("icons/icon_32x32.png");
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer c = stack.mallocInt(1);
            GLFWImage.Buffer images = GLFWImage.malloc(2, stack);
            ByteBuffer small = iconPixels(icon16, w, h, c);
            if (small == null) throw new IllegalStateException("Could not load icon: " + STBImage.stbi_failure_reason());
            images.position(0).width(w.get(0)).height(h.get(0)).pixels(small);
            ByteBuffer large = iconPixels(icon32, w, h, c);
            if (large == null) {
                STBImage.stbi_image_free(small);
                throw new IllegalStateException("Could not load icon: " + STBImage.stbi_failure_reason());
            }
            images.position(1).width(w.get(0)).height(h.get(0)).pixels(large);
            images.position(0);
            GLFW.glfwSetWindowIcon(window.getWindow(), images);
            STBImage.stbi_image_free(small);
            STBImage.stbi_image_free(large);
        } catch (IOException e) {
            LogUtils.getLogger().error("Couldn't set icon", e);
        }
    }

    private static ByteBuffer iconPixels(InputStream in, IntBuffer w, IntBuffer h, IntBuffer c) throws IOException {
        ByteBuffer data = null;
        try {
            data = TextureUtil.readResource(in);
            data.rewind();
            return STBImage.stbi_load_from_memory(data, w, h, c, 4);
        } finally {
            if (data != null) MemoryUtil.memFree(data);
        }
    }

    /** 1.19.2 {@code MacosUtil.loadIcon(stream)}: 1.19.3 opens the picture itself. */
    public static void loadMacIcon(java.io.InputStream icon) throws java.io.IOException {
        com.mojang.blaze3d.platform.MacosUtil.loadIcon(() -> icon);
    }
}
