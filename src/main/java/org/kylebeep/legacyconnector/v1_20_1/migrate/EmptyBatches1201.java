package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * 1.20.1's buffer source called {@code RenderType.end} for every batch that was begun, with or without vertices. 1.21.1 draws a batch only when it has some.
 * A mod's type that draws a vertex buffer of its own from {@code end} (its renderer only asks for the buffer, and writes nothing) was never drawn. Its
 * {@code end} is called here for an empty batch too; every other type is left as the game has it.
 * <p>
 * Only the game's own buffer source does this. A shader mod's source collects the batches and uploads the meshes itself; the 1.20.1 builds of those did not
 * call {@code end} for any batch either, so such a type was not drawn with shaders on then, and is not now.
 */
public final class EmptyBatches1201 {
    private static final ClassValue<Method> END = new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> type) {
            try {
                Method end = type.getMethod("end", CompatBufferBuilder.class, VertexSorting.class);
                end.setAccessible(true);
                return end;
            } catch (NoSuchMethodException e) {
                return null; // not a type of a 1.20.1 mod, or one that keeps the game's end
            }
        }
    };

    private EmptyBatches1201() {
    }

    /** The batch of {@code type} ended without a vertex. */
    public static void ended(RenderType type) {
        Method end = END.get(type.getClass());
        if (end == null) return;
        try {
            end.invoke(type, CompatBufferBuilder.ofEmptyBatch(type.mode(), type.format()), RenderSystem.getVertexSorting());
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
