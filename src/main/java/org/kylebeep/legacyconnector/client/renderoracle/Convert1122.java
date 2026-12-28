package org.kylebeep.legacyconnector.client.renderoracle;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

/** The version-specific objects of a trace: 1.12.2 vertex buffers decoded at record time, both games' framebuffers and locations. */
final class Convert1122 {
    private static final boolean LITTLE = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

    private Convert1122() {}

    /** {@link RenderTrace#converter}: a 1.12.2 BufferBuilder becomes the vertices the original uploader would have sent. */
    static Object convert(Object a) {
        if (a instanceof BufferBuilder b) return decode(b);
        return a;
    }

    /**
     * The vertices of a buffer as 1.12.2's WorldVertexBufferUploader drew them: position, texture unit 0 coordinates and the colour array
     * when the format has them (lightmap coordinates and normals do not reach the reference).
     */
    static RefDriver.BufferDraw decode(BufferBuilder buffer) {
        if (buffer.getVertexFormat() == null || buffer.getVertexCount() == 0) return new RefDriver.BufferDraw(buffer.getDrawMode(), new double[0], null, null, null);
        return decode(buffer.getByteBuffer().duplicate(), buffer.getVertexFormat(), buffer.getVertexCount(), buffer.getDrawMode(), buffer.isColorDisabled());
    }

    /** {@code n} vertices of a 1.12.2 vertex format from its raw bytes (a buffer builder's or a vertex buffer object's). */
    static RefDriver.BufferDraw decode(ByteBuffer raw, Object formatObject, int n, int mode, boolean noColor) {
        if (!(formatObject instanceof VertexFormat format) || n == 0) return new RefDriver.BufferDraw(mode, new double[0], null, null, null);
        ByteBuffer bytes = raw.duplicate().order(ByteOrder.nativeOrder());
        n = Math.min(n, format.getSize() == 0 ? 0 : bytes.limit() / format.getSize());
        int stride = format.getSize();
        int pos = -1, uv = -1, color = -1;
        VertexFormatElement posE = null, uvE = null, colorE = null;
        for (int k = 0; k < format.getElementCount(); k++) {
            VertexFormatElement e = format.getElement(k);
            switch (e.getUsage()) {
                case POSITION -> {
                    pos = format.getOffset(k);
                    posE = e;
                }
                case UV -> {
                    if (e.getIndex() == 0) {
                        uv = format.getOffset(k);
                        uvE = e;
                    }
                }
                case COLOR -> {
                    color = format.getOffset(k);
                    colorE = e;
                }
                default -> {
                }
            }
        }
        if (posE == null || posE.getType() != VertexFormatElement.EnumType.FLOAT)
            return new RefDriver.BufferDraw(0, null, null, null, "vertex format without a float position: " + format);
        if (uvE != null && uvE.getType() != VertexFormatElement.EnumType.FLOAT)
            return new RefDriver.BufferDraw(0, null, null, null, "vertex format with non-float texture coordinates: " + format);
        if (colorE != null && colorE.getType() != VertexFormatElement.EnumType.UBYTE)
            return new RefDriver.BufferDraw(0, null, null, null, "vertex format with a non-byte colour: " + format);
        if (colorE != null && noColor)
            return new RefDriver.BufferDraw(0, null, null, null, "noColor() on a format with colours (the original sent stale bytes)");
        double[] p = new double[n * 3];
        float[] c = colorE != null ? new float[n * 4] : null, t = uvE != null ? new float[n * 2] : null;
        int count = posE.getElementCount();
        for (int i = 0; i < n; i++) {
            int base = i * stride;
            for (int k = 0; k < 3; k++) p[i * 3 + k] = k < count ? bytes.getFloat(base + pos + k * 4) : 0;
            if (t != null) {
                t[i * 2] = bytes.getFloat(base + uv);
                t[i * 2 + 1] = bytes.getFloat(base + uv + 4);
            }
            if (c != null) {
                int b0 = bytes.get(base + color) & 255, b1 = bytes.get(base + color + 1) & 255, b2 = bytes.get(base + color + 2) & 255,
                        b3 = bytes.get(base + color + 3) & 255;
                int r = LITTLE ? b0 : b3, g = LITTLE ? b1 : b2, b = LITTLE ? b2 : b1, al = LITTLE ? b3 : b0;
                c[i * 4] = r / 255.0F;
                c[i * 4 + 1] = g / 255.0F;
                c[i * 4 + 2] = b / 255.0F;
                c[i * 4 + 3] = al / 255.0F;
            }
        }
        return new RefDriver.BufferDraw(mode, p, c, t, null);
    }

    /** The modern target behind a 1.7.10 or 1.12.2 Framebuffer (null for anything else or before creation). */
    static RenderTarget targetOf(Object fb) {
        if (fb instanceof legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer f) return f.mcc$target();
        if (fb instanceof legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer f) return f.mcc$target();
        return null;
    }

    static int fboOf(Object fb) {
        if (fb instanceof legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer f) return f.framebufferObject;
        if (fb instanceof legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer f) return f.framebufferObject;
        return -1;
    }

    static int textureOf(Object fb) {
        if (fb instanceof legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer f) return f.framebufferTexture;
        if (fb instanceof legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer f) return f.framebufferTexture;
        return -1;
    }

    /** The modern texture a legacy Identifier binds (the texture managers' own mapping). */
    static Identifier modernLocation(Object legacy) {
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation l) return TextureLocations.modern(l);
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation l)
            return legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$modern(l);
        return null;
    }
}
