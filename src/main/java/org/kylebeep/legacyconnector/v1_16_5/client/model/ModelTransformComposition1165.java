package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.dispatch.ModelState;

/** Forge 36's {@code ModelTransformComposition}: two model states applied one after the other (root and part transformations alike). */
public class ModelTransformComposition1165 implements ModelState, PartTransforms1165 {
    private final ModelState first;
    private final ModelState second;
    private final boolean uvLock;

    public ModelTransformComposition1165(ModelState first, ModelState second) {
        this(first, second, false);
    }

    public ModelTransformComposition1165(ModelState first, ModelState second, boolean uvLock) {
        this.first = first;
        this.second = second;
        this.uvLock = uvLock;
    }

    @Override
    public boolean isUvLocked() {
        return uvLock;
    }

    @Override
    public Transformation getRotation() {
        return first.getRotation().compose(second.getRotation());
    }

    @Override
    public Transformation getPartTransformation(Object part) {
        return PartTransforms1165.of(first, part).compose(PartTransforms1165.of(second, part));
    }
}
