package org.kylepitcock.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

/**
 * Forge 36's {@code IVertexConsumer}: a sink for quad data element by element (an element of {@link #getVertexFormat()}, its values as floats). Forge
 * 39 dropped the element pipeline; forward stage A1 renames the interface here ({@code forward/1.16.5/forge-classes.tsv}), with the builders and
 * transformers mods used it with ({@link BakedQuadBuilder1165}, {@link VertexTransformer1165}, {@link TRSRTransformer1165}, {@link LightUtil1165}).
 */
public interface IVertexConsumer1165 {
    VertexFormat getVertexFormat();

    void setQuadTint(int tint);

    void setQuadOrientation(Direction orientation);

    void setApplyDiffuseLighting(boolean diffuse);

    void setTexture(TextureAtlasSprite texture);

    void put(int element, float... data);
}
