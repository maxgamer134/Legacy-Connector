package org.kylebeep.legacyconnector.v1_14_4.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** 1.14's {@code BreakingQuad(quad, sprite)}: the quad with the same part of another sprite; 1.15 draws cracks another way. */
public class BreakingQuad1144 extends BakedQuad {
    public BreakingQuad1144(BakedQuad quad, TextureAtlasSprite sprite) {
        super(retextured(quad, sprite), quad.materialInfo().tintIndex(), quad.direction(), sprite, quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion());
    }

    private static int[] retextured(BakedQuad quad, TextureAtlasSprite sprite) {
        int[] data = quad.getVertices().clone();
        int size = data.length / 4, uv = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / 4;
        TextureAtlasSprite old = quad.materialInfo().sprite();
        for (int vertex = 0; vertex < 4; vertex++) {
            int at = vertex * size + uv;
            data[at] = Float.floatToRawIntBits(sprite.getU(old.getUOffset(Float.intBitsToFloat(data[at]))));
            data[at + 1] = Float.floatToRawIntBits(sprite.getV(old.getVOffset(Float.intBitsToFloat(data[at + 1]))));
        }
        return data;
    }
}
