package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Surfaces of a legacy item in a slot: every vertex gets the normal that takes the brightness the old slot lights gave its own ({@link SlotLight}). */
final class SlotNormalConsumer implements VertexConsumer {
    private final VertexConsumer delegate;
    private final SlotLight light;
    private final boolean lit;

    private final SlotLight.Lights old;

    SlotNormalConsumer(VertexConsumer delegate, SlotLight light, boolean lit) {
        this(delegate, light, lit, SlotLight.OLD);
    }

    /** In the world: the matrices the draw is under, to light it as GL did ({@link GlNormals}); in a slot null. */
    private final PoseStack world;
    private final boolean rescale, normalize;
    private GlNormals gl;

    SlotNormalConsumer(VertexConsumer delegate, SlotLight light, boolean lit, SlotLight.Lights old) {
        this(delegate, light, lit, old, null, false, false);
    }

    /** A lit draw in the world. */
    SlotNormalConsumer(VertexConsumer delegate, SlotLight light, SlotLight.Lights old, PoseStack world, boolean rescale, boolean normalize) {
        this(delegate, light, true, old, world, rescale, normalize);
    }

    private SlotNormalConsumer(VertexConsumer delegate, SlotLight light, boolean lit, SlotLight.Lights old, PoseStack world, boolean rescale, boolean normalize) {
        this.world = world;
        this.rescale = rescale;
        this.normalize = normalize;
        this.old = old;
        this.delegate = delegate;
        this.light = light;
        this.lit = lit;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        delegate.addVertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        delegate.setColor(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        delegate.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        delegate.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        delegate.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        if (!lit) light.unlit(delegate);
        else if (world == null) light.lit(delegate, old, x, y, z);
        else {
            PoseStack.Pose pose = world.last(); // the caller may go on turning it between two boxes
            if (gl == null || !gl.fits(pose, old, rescale, normalize)) gl = GlNormals.of(pose, old, rescale, normalize);
            light.put(delegate, gl.brightness(x, y, z));
        }
        return this;
    }
}
