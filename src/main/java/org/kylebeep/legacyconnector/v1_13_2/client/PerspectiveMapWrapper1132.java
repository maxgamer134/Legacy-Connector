package org.kylebeep.legacyconnector.v1_13_2.client;

import com.google.common.collect.ImmutableMap;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_14_4.client.model.IModelState1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.PerspectiveMapWrapper1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.TRSRTransformation1144;

/**
 * Forge 25's {@code PerspectiveMapWrapper}: its overrides are the wrapped model's own, so a model they choose is drawn with that model's transformations.
 * Forge 28 gave the chosen model the wrapper's.
 */
public class PerspectiveMapWrapper1132 extends PerspectiveMapWrapper1144 {
    private final BakedModel wrapped;

    public PerspectiveMapWrapper1132(BakedModel parent, ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms) {
        super(parent, transforms);
        this.wrapped = parent;
    }

    public PerspectiveMapWrapper1132(BakedModel parent, IModelState1144 state) {
        this(parent, getTransforms(state));
    }

    @Override
    public ItemOverrides getOverrides() {
        return wrapped.getOverrides();
    }
}
