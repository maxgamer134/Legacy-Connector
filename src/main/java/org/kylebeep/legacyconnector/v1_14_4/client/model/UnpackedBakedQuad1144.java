package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.v1_16_5.client.pipeline.IVertexConsumer1165;

/** Forge 28's {@code UnpackedBakedQuad} (Forge 31: {@code BakedQuadBuilder}): a quad made of floats per vertex and element, packed when it is made. */
public class UnpackedBakedQuad1144 extends BakedQuad {
    protected final float[][][] unpackedData;
    protected final VertexFormat format;
    protected boolean packed = true;

    public UnpackedBakedQuad1144(float[][][] unpackedData, int tint, Direction orientation, TextureAtlasSprite texture, boolean applyDiffuseLighting,
            VertexFormat format) {
        super(Quads1144.packTurned(orientation, unpackedData, format), tint, Quads1144.side(orientation, unpackedData, format), texture, applyDiffuseLighting);
        this.unpackedData = unpackedData;
        this.format = format;
    }

    public static class Builder implements IVertexConsumer1165 {
        private final VertexFormat format;
        private final float[][][] unpackedData;
        private int tint = -1;
        private Direction orientation;
        private TextureAtlasSprite texture;
        private boolean applyDiffuseLighting = true;
        private int vertices;
        private int elements;
        private boolean full;

        public Builder(VertexFormat format) {
            this.format = format;
            this.unpackedData = new float[4][format.getElements().size()][4];
        }

        @Override
        public VertexFormat getVertexFormat() {
            return format;
        }

        /** Forge 28 shrank the UVs towards the sprite's centre when asked; the host's sprites need no contraction. */
        public void setContractUVs(boolean value) {}

        @Override
        public void setQuadTint(int tint) {
            this.tint = tint;
        }

        @Override
        public void setQuadOrientation(Direction orientation) {
            this.orientation = orientation;
        }

        @Override
        public void setTexture(TextureAtlasSprite texture) {
            this.texture = texture;
        }

        @Override
        public void setApplyDiffuseLighting(boolean diffuse) {
            this.applyDiffuseLighting = diffuse;
        }

        @Override
        public void put(int element, float... data) {
            for (int i = 0; i < 4; i++) unpackedData[vertices][element][i] = i < data.length ? data[i] : 0;
            if (++elements == format.getElements().size()) {
                vertices++;
                elements = 0;
            }
            if (vertices == 4) full = true;
        }

        public UnpackedBakedQuad1144 build() {
            if (!full) throw new IllegalStateException("not enough data");
            if (texture == null) throw new IllegalStateException("texture not set");
            return new UnpackedBakedQuad1144(unpackedData, tint, orientation, texture, applyDiffuseLighting, format);
        }
    }
}
