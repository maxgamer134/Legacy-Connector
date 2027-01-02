package org.kylebeep.legacyconnector.v1_19_2.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Field;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * The shared index buffers as a mod drew with them before 1.19.3: asked for with the number of indices, then bound by its GL name. 1.21.1 gives the
 * buffer without a count, fills it when it is bound, and keeps the name to itself.
 */
public final class IndexBuffers1192 {
    private static final int ELEMENT_ARRAY_BUFFER = 34963;
    private static Field name;

    private IndexBuffers1192() {}

    /** {@code RenderSystem.getSequentialBuffer(mode, indexCount)}: the buffer holds that many indices afterwards and is not bound. */
    public static RenderSystem.AutoStorageIndexBuffer getSequentialBuffer(VertexFormat.Mode mode, int indexCount) {
        RenderSystem.AutoStorageIndexBuffer buffer = RenderSystem.getSequentialBuffer(mode);
        buffer.bind(indexCount);
        GlStateManager._glBindBuffer(ELEMENT_ARRAY_BUFFER, 0);
        return buffer;
    }

    /** {@code AutoStorageIndexBuffer.name()}. */
    public static int name(RenderSystem.AutoStorageIndexBuffer buffer) {
        try {
            if (name == null) name = ObfuscationReflectionHelper.findField(RenderSystem.AutoStorageIndexBuffer.class, "name");
            return name.getInt(buffer);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
