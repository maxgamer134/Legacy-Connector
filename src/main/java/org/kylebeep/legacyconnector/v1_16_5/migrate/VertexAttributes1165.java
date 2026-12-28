package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * A 1.16 vertex buffer drawn by a shader of another vertex format. 1.16 drew a mod's own {@code VertexBuffer} with the fixed-function pipeline: an
 * attribute the buffer did not carry took GL's current value ({@code glMultiTexCoord2f} on the lightmap and overlay units, the current colour and
 * normal). 1.17+ draws it with the shader the render state set, which binds its attributes by position in its own format, so a buffer of position,
 * colour, texture and normal fed its normals to the shader's lightmap coordinate: the lightmap fetch fell outside the texture, the cutout discarded
 * every fragment and nothing was drawn (under a shader pack the mismatched attributes drew streaks across the view).
 *
 * <p>Around such a draw the buffer's vertex array is pointed at the shader's attributes by name: each attribute the buffer has reads it from the
 * buffer, each one it lacks reads GL's current value as 1.16 did. The buffer's own layout is put back after the draw. Render thread only.
 */
public final class VertexAttributes1165 {
    private VertexAttributes1165() {}

    /** Where a shader attribute reads from: the buffer's element at {@code offset}, or GL's current value when the buffer has none ({@code -1}). */
    public record Source(String name, VertexFormatElement element, int offset) {
        public boolean fromBuffer() {
            return offset >= 0;
        }
    }

    /** Each attribute {@code shader} reads, in its order, and where it comes from in a buffer of format {@code drawn}. Pure, unit tested. */
    public static Source[] plan(VertexFormat shader, VertexFormat drawn) {
        List<VertexFormatElement> elements = shader.getElements();
        List<String> names = shader.getElementAttributeNames();
        Source[] out = new Source[elements.size()];
        for (int i = 0; i < out.length; i++) {
            VertexFormatElement e = elements.get(i);
            out[i] = new Source(names.get(i), e, drawn.contains(e) ? drawn.getOffset(e) : -1);
        }
        return out;
    }

    /** Whether a draw of {@code drawn} with a shader of {@code read} needs its attributes pointed by name. */
    public static boolean needed(VertexFormat read, VertexFormat drawn) {
        return read != null && drawn != null && !read.equals(drawn);
    }

    private static final Map<ShaderInstance, int[]> LOCATIONS = new WeakHashMap<>();

    /**
     * Points the bound vertex array of a buffer of format {@code drawn} (vertices in {@code vertexBufferId}) at {@code shader}'s attributes;
     * returns the locations it set (for {@link #restore}).
     */
    public static int[] bind(ShaderInstance shader, VertexFormat drawn, int vertexBufferId) {
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBufferId); // the pointers below read the bound array buffer
        Source[] plan = plan(shader.getVertexFormat(), drawn);
        int[] locations = LOCATIONS.computeIfAbsent(shader, s -> {
            int[] l = new int[plan.length];
            for (int i = 0; i < l.length; i++) l[i] = location(s.getId(), plan[i].name());
            return l;
        });
        int stride = drawn.getVertexSize();
        for (int i = 0; i < plan.length; i++) {
            int location = locations[i];
            if (location < 0) continue; // an attribute the program does not use
            Source source = plan[i];
            if (source.fromBuffer()) {
                GlStateManager._enableVertexAttribArray(location);
                source.element().setupBufferState(location, source.offset(), stride);
            } else {
                GlStateManager._disableVertexAttribArray(location);
                current(location, source.element());
            }
        }
        return locations;
    }

    /**
     * The program's location of attribute {@code name}: an Iris shader pack's program ({@code ExtendedShader}) reads the core inputs under Iris's
     * own names ({@code iris_Position}, {@code iris_UV2}, ...), its own inputs ({@code mc_Entity}, {@code at_tangent}) under theirs; -1: unused.
     */
    static int location(int program, String name) {
        int l = GL20.glGetAttribLocation(program, name);
        return l >= 0 ? l : GL20.glGetAttribLocation(program, "iris_" + name);
    }

    /** GL's current value of an attribute the buffer does not carry. */
    private static void current(int location, VertexFormatElement e) {
        switch (e.usage()) {
            case COLOR -> GL20.glVertexAttrib4f(location, 1.0F, 1.0F, 1.0F, 1.0F);
            case NORMAL -> GL20.glVertexAttrib3f(location, 0.0F, 0.0F, 1.0F);
            case UV -> {
                // the unit's coordinate from glMultiTexCoord2f: index 0 texture, 1 overlay, 2 lightmap; the short ones are integer attributes
                float s = GlFixed1165.currentTexCoordS(e.index()), t = GlFixed1165.currentTexCoordT(e.index());
                if (e.type() == VertexFormatElement.Type.FLOAT) GL20.glVertexAttrib2f(location, s, t);
                else GL30.glVertexAttribI2i(location, (int) s, (int) t);
            }
            default -> {
                // other attributes keep GL's current value
            }
        }
    }

    /** Puts back the buffer's own layout ({@code VertexFormat.setupBufferState}) after a draw {@link #bind} set up. */
    public static void restore(int[] locations, VertexFormat drawn, int vertexBufferId) {
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBufferId);
        for (int location : locations) {
            if (location >= 0) GlStateManager._disableVertexAttribArray(location);
        }
        List<VertexFormatElement> elements = drawn.getElements();
        int stride = drawn.getVertexSize();
        for (int j = 0; j < elements.size(); j++) {
            GlStateManager._enableVertexAttribArray(j);
            elements.get(j).setupBufferState(j, drawn.getOffset(elements.get(j)), stride);
        }
    }
}
