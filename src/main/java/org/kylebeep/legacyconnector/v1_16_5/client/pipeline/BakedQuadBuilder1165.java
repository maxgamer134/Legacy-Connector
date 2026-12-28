package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

/** Forge 36's {@code BakedQuadBuilder}: four vertices put element by element in the block format, then {@link #build()} packs the quad. */
public class BakedQuadBuilder1165 implements IVertexConsumer1165 {
    private static final int SIZE = 4;

    private final VertexFormat format = DefaultVertexFormat.BLOCK;
    private final float[][][] unpackedData;
    private int tint = -1;
    private Direction orientation = Direction.UP;
    private TextureAtlasSprite texture;
    private boolean applyDiffuseLighting = true;
    private int vertices = 0;
    private int elements = 0;
    private boolean full = false;

    public BakedQuadBuilder1165() {
        unpackedData = new float[SIZE][format.getElements().size()][4];
    }

    public BakedQuadBuilder1165(TextureAtlasSprite texture) {
        this();
        this.texture = texture;
    }

    @Override
    public VertexFormat getVertexFormat() {
        return format;
    }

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

    /** Forge 36 shrank the UVs towards the sprite's centre when asked; the host's sprites need no contraction. */
    public void setContractUVs(boolean value) {
    }

    @Override
    public void put(int element, float... data) {
        for (int i = 0; i < 4; i++) unpackedData[vertices][element][i] = i < data.length ? data[i] : 0;
        elements++;
        if (elements == format.getElements().size()) {
            vertices++;
            elements = 0;
        }
        if (vertices == SIZE) full = true;
    }

    public BakedQuad build() {
        if (!full) throw new IllegalStateException("not enough data");
        if (texture == null) throw new IllegalStateException("texture not set");
        int[] packed = new int[format.getVertexSize() / 4 * SIZE];
        for (int v = 0; v < SIZE; v++) {
            for (int e = 0; e < format.getElements().size(); e++) LightUtil1165.pack(unpackedData[v][e], packed, format, v, e);
        }
        return new BakedQuad(packed, tint, orientation, texture, applyDiffuseLighting);
    }
}
