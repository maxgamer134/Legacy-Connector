package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.math.Transformation;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Forge 36's {@code TRSRTransformer}: positions and normals of the quads passing through, transformed. */
public class TRSRTransformer1165 extends VertexTransformer1165 {
    private final Transformation transform;

    public TRSRTransformer1165(IVertexConsumer1165 parent, Transformation transform) {
        super(parent);
        this.transform = transform;
    }

    @Override
    public void put(int element, float... data) {
        VertexFormatElement.Usage usage = parent.getVertexFormat().getElements().get(element).usage();
        if (usage == VertexFormatElement.Usage.POSITION && data.length >= 3) {
            Vector4f pos = new Vector4f(data[0], data[1], data[2], 1.0F);
            transform.getMatrixCopy().transform(pos);
            data = new float[] {pos.x(), pos.y(), pos.z(), pos.w()};
        } else if (usage == VertexFormatElement.Usage.NORMAL && data.length >= 3) {
            Vector3f normal = new Vector3f(data[0], data[1], data[2]);
            transform.getNormalMatrix().transform(normal);
            normal.normalize();
            data = data.length > 3 ? new float[] {normal.x(), normal.y(), normal.z(), data[3]} : new float[] {normal.x(), normal.y(), normal.z()};
        }
        super.put(element, data);
    }
}
