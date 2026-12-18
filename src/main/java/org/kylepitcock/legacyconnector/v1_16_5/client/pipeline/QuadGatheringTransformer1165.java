package org.kylepitcock.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * Forge 36's {@code QuadGatheringTransformer}: collects the four vertices of a quad element by element ({@link #put}), then hands the whole quad to
 * {@link #processQuad()}; subclasses pass the result on to {@link #parent}. Field names and types are Forge 36's (mods' subclasses read them).
 */
public abstract class QuadGatheringTransformer1165 implements IVertexConsumer1165 {
    protected IVertexConsumer1165 parent;
    protected VertexFormat format;
    protected int vertices = 0;
    /** The number of floats each element of the format carries (as the first vertex put them). */
    protected byte[] dataLength = null;
    protected float[][][] quadData = null;

    public void setParent(IVertexConsumer1165 parent) {
        this.parent = parent;
    }

    public void setVertexFormat(VertexFormat format) {
        this.format = format;
        this.dataLength = new byte[format.getElements().size()];
        this.quadData = new float[format.getElements().size()][4][4];
        this.vertices = 0;
    }

    @Override
    public VertexFormat getVertexFormat() {
        return format;
    }

    @Override
    public void put(int element, float... data) {
        System.arraycopy(data, 0, quadData[element][vertices], 0, Math.min(data.length, 4));
        if (vertices == 0) dataLength[element] = (byte) data.length;
        if (element == format.getElements().size() - 1) vertices++;
        if (vertices == 4) {
            vertices = 0;
            processQuad();
        }
    }

    protected abstract void processQuad();
}
