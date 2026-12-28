package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.core.client.FaceCorners;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Buffer1144;
import org.kylebeep.legacyconnector.v1_16_5.client.pipeline.LightUtil1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.VertexCompat;

/**
 * 1.14.4's baked quads, which named their vertex format (Forge 28: {@code BLOCK} without a normal, or {@code ITEM} with one, 7 ints a vertex); since 1.15 every
 * quad is in the block format (8 ints: position, colour, uv, light, normal). Quads a mod packs itself are brought to that here.
 */
public final class Quads1144 {
    private Quads1144() {}

    /** Forge's {@code ITEM} as 1.14.4 laid it out in memory (position, colour, uv, normal, one byte of padding); Minecraft's own has the uv before the colour. */
    private static final class Item {
        static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
                .add("UV0", VertexFormatElement.UV0).add("Normal", VertexFormatElement.NORMAL).padding(1).build();
    }

    private static final int OLD_INTS = 7, INTS = 8;

    /** {@code new BakedQuad(data, tint, side, sprite, diffuse, format)}. */
    public static BakedQuad create(int[] data, int tint, Direction side, TextureAtlasSprite sprite, boolean diffuse, VertexFormat format) {
        int[] packed = toBlock(data, format);
        Direction face = side != null ? side : facing(packed);
        return new BakedQuad(FaceCorners.inModernOrder(packed, face), tint, face, sprite, diffuse);
    }

    /** {@code quad.getFormat()}. */
    public static VertexFormat getFormat(BakedQuad quad) {
        return DefaultVertexFormat.BLOCK;
    }

    /** 1.14.4 quad data of 7 ints a vertex in today's block format; data that has 8 already stays as it is. */
    public static int[] toBlock(int[] data, VertexFormat format) {
        if (data.length != OLD_INTS * 4) return data;
        boolean item = DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.equals(format);
        int[] out = new int[INTS * 4];
        for (int v = 0; v < 4; v++) {
            System.arraycopy(data, v * OLD_INTS, out, v * INTS, 6);
            int last = data[v * OLD_INTS + 6];
            if (item) out[v * INTS + 7] = last;
            else out[v * INTS + 6] = last;
        }
        fillNormals(out);
        return out;
    }

    /** Vertices without a normal get the one of the quad's plane (1.14.4 drew blocks without normals). */
    private static void fillNormals(int[] block) {
        Vector3f n = null;
        for (int v = 0; v < 4; v++) {
            int at = v * INTS + 7;
            if ((block[at] & 0xFFFFFF) != 0) continue;
            if (n == null) n = normal(block);
            block[at] = (Math.round(n.x() * 127) & 0xFF) | (Math.round(n.y() * 127) & 0xFF) << 8 | (Math.round(n.z() * 127) & 0xFF) << 16;
        }
    }

    private static Vector3f position(int[] block, int v) {
        int at = v * INTS;
        return new Vector3f(Float.intBitsToFloat(block[at]), Float.intBitsToFloat(block[at + 1]), Float.intBitsToFloat(block[at + 2]));
    }

    private static Vector3f normal(int[] block) {
        Vector3f a = position(block, 2).sub(position(block, 0)), b = position(block, 3).sub(position(block, 1));
        Vector3f n = a.cross(b);
        return n.lengthSquared() < 1.0E-12F ? new Vector3f(0, 1, 0) : n.normalize();
    }

    private static Direction facing(int[] block) {
        Vector3f n = normal(block);
        return Direction.getApproximateNearest(n.x(), n.y(), n.z());
    }

    /** Unpacked quad data (vertex, element of {@code format}, components) as block format ints. */
    static int[] pack(float[][][] data, VertexFormat format) {
        int[] out = new int[INTS * 4];
        VertexFormat block = DefaultVertexFormat.BLOCK;
        for (int e = 0; e < format.getElements().size(); e++) {
            int to = block.getElements().indexOf(format.getElements().get(e));
            if (to < 0) continue;
            for (int v = 0; v < 4; v++) if (data[v][e] != null) LightUtil1165.pack(data[v][e], out, block, v, to);
        }
        if (!format.hasColor()) for (int v = 0; v < 4; v++) out[v * INTS + 3] = -1;
        fillNormals(out);
        return out;
    }

    /** {@link #pack} for a baked quad: Forge's light pipeline (on by default up to 1.14.4) shaded a corner by its place, not by its turn. */
    static int[] packTurned(Direction side, float[][][] data, VertexFormat format) {
        int[] packed = pack(data, format);
        return FaceCorners.inModernOrder(packed, side != null ? side : facing(packed));
    }

    static Direction side(Direction side, float[][][] data, VertexFormat format) {
        return side != null ? side : facing(pack(data, format));
    }

    // ------------------------------------------------------------------ LightUtil

    /** The layout {@code format}'s packed data has in 1.14.4 code, with the element's index in it. */
    private static VertexFormat layout(VertexFormat format) {
        return DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.equals(format) ? Item.FORMAT : format;
    }

    private static int element(VertexFormat format, VertexFormat layout, int e) {
        return format == layout ? e : layout.getElements().indexOf(format.getElements().get(e));
    }

    public static void unpack(int[] from, float[] to, VertexFormat format, int v, int e) {
        VertexFormat layout = layout(format);
        LightUtil1165.unpack(from, to, layout, v, element(format, layout, e));
    }

    public static void pack(float[] from, int[] to, VertexFormat format, int v, int e) {
        VertexFormat layout = layout(format);
        LightUtil1165.pack(from, to, layout, v, element(format, layout, e));
    }

    /** {@code LightUtil.diffuseLight(side)}. */
    public static float diffuseLight(Direction side) {
        return switch (side) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            default -> 0.6F;
        };
    }

    /** {@code LightUtil.renderQuadColor(buffer, quad, argb)}: the quad's vertices with their colour multiplied by {@code argb}. */
    public static void renderQuadColor(CompatBufferBuilder buffer, BakedQuad quad, int argb) {
        int[] d = quad.getVertices();
        float a = (argb >>> 24) / 255.0F, r = (argb >> 16 & 0xFF) / 255.0F, g = (argb >> 8 & 0xFF) / 255.0F, b = (argb & 0xFF) / 255.0F;
        for (int v = 0; v < 4; v++) {
            int at = v * INTS, color = d[at + 3], light = d[at + 6], n = d[at + 7];
            Buffer1144.vertex(buffer, Float.intBitsToFloat(d[at]), Float.intBitsToFloat(d[at + 1]), Float.intBitsToFloat(d[at + 2]));
            // packed colours are ABGR
            VertexCompat.color(buffer, Math.round((color & 0xFF) * r), Math.round((color >> 8 & 0xFF) * g), Math.round((color >> 16 & 0xFF) * b),
                    Math.round((color >>> 24) * a));
            VertexCompat.uv(buffer, Float.intBitsToFloat(d[at + 4]), Float.intBitsToFloat(d[at + 5]));
            VertexCompat.uv2(buffer, light & 0xFFFF, light >>> 16);
            VertexCompat.normal(buffer, (byte) n / 127.0F, (byte) (n >> 8) / 127.0F, (byte) (n >> 16) / 127.0F);
            VertexCompat.endVertex(buffer);
        }
    }
}
