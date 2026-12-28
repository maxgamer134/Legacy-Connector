package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;

/** Forge 36's {@code LightUtil}: packing quad data to and from a vertex format element by element, as Forge did, on the host's formats. */
public final class LightUtil1165 {
    private LightUtil1165() {}

    /** Forge 36's {@code LightUtil.getLightOffset(v)}: the int index of vertex {@code v}'s packed light in a block-format quad (8 ints a vertex, light 7th). */
    public static int getLightOffset(int v) {
        return v * 8 + 6;
    }

    public static float diffuseLight(float x, float y, float z) {
        return Math.min(x * x * 0.6F + y * y * ((3.0F + y) / 4.0F) + z * z * 0.8F, 1.0F);
    }

    /** The shade of a side: 0.5 below, 1 above, 0.8 north and south, 0.6 east and west (Forge for 1.15.2 to 1.18.2). */
    public static float diffuseLight(net.minecraft.core.Direction side) {
        return switch (side) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            default -> 0.6F;
        };
    }

    /** Index of each element of {@code from} in {@code to}, or the size of {@code to} for one it does not have. */
    public static int[] mapFormats(VertexFormat from, VertexFormat to) {
        List<VertexFormatElement> fromElements = from.getElements();
        List<VertexFormatElement> toElements = to.getElements();
        int[] map = new int[fromElements.size()];
        for (int i = 0; i < map.length; i++) {
            int j = toElements.indexOf(fromElements.get(i));
            map[i] = j < 0 ? toElements.size() : j;
        }
        return map;
    }

    /** {@code quad.pipe(consumer)}: the quad's attributes, then each vertex's elements the consumer's format has (empty for the others). */
    public static void putBakedQuad(IVertexConsumer1165 consumer, BakedQuad quad) {
        consumer.setTexture(quad.materialInfo().sprite());
        consumer.setQuadOrientation(quad.direction());
        if (quad.isTinted()) consumer.setQuadTint(quad.materialInfo().tintIndex());
        consumer.setApplyDiffuseLighting(quad.materialInfo().shade());
        float[] data = new float[4];
        VertexFormat formatFrom = consumer.getVertexFormat();
        VertexFormat formatTo = DefaultVertexFormat.BLOCK;
        int countFrom = formatFrom.getElements().size();
        int countTo = formatTo.getElements().size();
        int[] map = mapFormats(formatFrom, formatTo);
        for (int v = 0; v < 4; v++) {
            for (int e = 0; e < countFrom; e++) {
                if (map[e] != countTo) {
                    unpack(quad.getVertices(), data, formatTo, v, map[e]);
                    consumer.put(e, data);
                } else {
                    consumer.put(e);
                }
            }
        }
    }

    /** {@code BakedQuad.pipe(consumer)} as a call. */
    public static void pipe(BakedQuad quad, IVertexConsumer1165 consumer) {
        putBakedQuad(consumer, quad);
    }

    public static void unpack(int[] from, float[] to, VertexFormat formatFrom, int v, int e) {
        VertexFormatElement element = formatFrom.getElements().get(e);
        int length = Math.min(4, to.length);
        int vertexStart = v * formatFrom.getVertexSize() + formatFrom.getOffset(element);
        int count = element.count();
        VertexFormatElement.Type type = element.type();
        int size = type.size();
        int mask = (256 << (8 * (size - 1))) - 1;
        for (int i = 0; i < length; i++) {
            if (i < count) {
                int pos = vertexStart + size * i;
                int index = pos >> 2;
                int offset = pos & 3;
                int bits = from[index];
                bits = bits >>> (offset * 8);
                if ((pos + size - 1) / 4 != index) bits |= from[index + 1] << ((4 - offset) * 8);
                bits &= mask;
                if (type == VertexFormatElement.Type.FLOAT) {
                    to[i] = Float.intBitsToFloat(bits);
                } else if (type == VertexFormatElement.Type.UBYTE || type == VertexFormatElement.Type.USHORT) {
                    to[i] = (float) bits / mask;
                } else if (type == VertexFormatElement.Type.UINT) {
                    to[i] = (float) ((double) (bits & 0xFFFFFFFFL) / 0xFFFFFFFFL);
                } else if (type == VertexFormatElement.Type.BYTE) {
                    to[i] = ((float) (byte) bits) / (mask >> 1);
                } else if (type == VertexFormatElement.Type.SHORT) {
                    to[i] = ((float) (short) bits) / (mask >> 1);
                } else if (type == VertexFormatElement.Type.INT) {
                    to[i] = (float) ((double) (bits & 0xFFFFFFFFL) / (0xFFFFFFFFL >> 1));
                }
            } else {
                to[i] = (i == 3 && element.usage() == VertexFormatElement.Usage.POSITION) ? 1 : 0;
            }
        }
    }

    public static void pack(float[] from, int[] to, VertexFormat formatTo, int v, int e) {
        VertexFormatElement element = formatTo.getElements().get(e);
        int vertexStart = v * formatTo.getVertexSize() + formatTo.getOffset(element);
        int count = element.count();
        VertexFormatElement.Type type = element.type();
        int size = type.size();
        int mask = (256 << (8 * (size - 1))) - 1;
        for (int i = 0; i < 4; i++) {
            if (i < count) {
                int pos = vertexStart + size * i;
                int index = pos >> 2;
                int offset = pos & 3;
                int bits;
                float f = i < from.length ? from[i] : 0;
                if (type == VertexFormatElement.Type.FLOAT) {
                    bits = Float.floatToRawIntBits(f);
                } else if (type == VertexFormatElement.Type.UBYTE || type == VertexFormatElement.Type.USHORT || type == VertexFormatElement.Type.UINT) {
                    bits = Math.round(f * mask);
                } else {
                    bits = Math.round(f * (mask >> 1));
                }
                to[index] &= ~(mask << (offset * 8));
                to[index] |= (bits & mask) << (offset * 8);
                // a value that crosses into the next int (not in the host's formats; kept as Forge had it)
            }
        }
    }

    /** {@code LightUtil.setLightData(quad, light)}: the packed light of each vertex. */
    public static void setLightData(BakedQuad quad, int light) {
        int[] data = quad.getVertices();
        VertexFormat format = DefaultVertexFormat.BLOCK;
        int stride = format.getVertexSize() / 4;
        int at = format.getOffset(VertexFormatElement.UV2) / 4;
        for (int v = 0; v < 4; v++) data[v * stride + at] = light;
    }
}
