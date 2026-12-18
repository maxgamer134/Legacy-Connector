package org.kylepitcock.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

/** Forge 36's {@code VertexTransformer}: a consumer that passes everything to its parent; subclasses change what goes through. */
public class VertexTransformer1165 implements IVertexConsumer1165 {
    protected final IVertexConsumer1165 parent;

    public VertexTransformer1165(IVertexConsumer1165 parent) {
        this.parent = parent;
    }

    @Override
    public VertexFormat getVertexFormat() {
        return parent.getVertexFormat();
    }

    @Override
    public void setQuadTint(int tint) {
        parent.setQuadTint(tint);
    }

    @Override
    public void setTexture(TextureAtlasSprite texture) {
        parent.setTexture(texture);
    }

    @Override
    public void setQuadOrientation(Direction orientation) {
        parent.setQuadOrientation(orientation);
    }

    @Override
    public void setApplyDiffuseLighting(boolean diffuse) {
        parent.setApplyDiffuseLighting(diffuse);
    }

    @Override
    public void put(int element, float... data) {
        parent.put(element, data);
    }
}
