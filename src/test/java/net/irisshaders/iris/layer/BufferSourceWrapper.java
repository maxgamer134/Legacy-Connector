package net.irisshaders.iris.layer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Stands in for Iris's wrapper, which it hands every entity and block entity renderer under a shader pack: the same name and the same way back. */
public final class BufferSourceWrapper implements MultiBufferSource {
    private final MultiBufferSource original;

    public BufferSourceWrapper(MultiBufferSource original) {
        this.original = original;
    }

    public MultiBufferSource getOriginal() {
        return original;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return original.getBuffer(type);
    }
}
