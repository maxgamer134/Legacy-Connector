package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.dispatch.ModelState;

/**
 * Forge 36's {@code IModelTransform.getPartTransformation(Object part)}: a model state could carry one transformation per part (an item display context,
 * a model part name). 1.19 dropped part transformations from {@code ModelState}; the layer's model states that still carry them implement this.
 */
public interface PartTransforms1165 {
    Transformation getPartTransformation(Object part);

    /** {@code state.getPartTransformation(part)} on any model state: identity for one that carries no part transformations (Forge 36's default). */
    static Transformation of(ModelState state, Object part) {
        if (state instanceof PartTransforms1165 parts) return parts.getPartTransformation(part);
        return Transformation.identity();
    }
}
