package org.kylebeep.legacyconnector.v1_18_2.client.model;

import java.util.List;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/**
 * Forge 36 to 40's {@code BakedModelWrapper}. An item was drawn with the quads of the model itself unless that model said it is layered, and the wrapper did not
 * pass that question on. NeoForge's asks the wrapped model for its passes, so the quads of a mod's wrapper were never drawn in an item.
 */
public abstract class BakedModelWrapper1182<T extends BakedModel> extends BakedModelWrapper<T> {
    public BakedModelWrapper1182(T originalModel) {
        super(originalModel);
    }

    /** A class with its own {@code getLayerModels} has this method from the loader (the {@code self:} row of forward/1.18.2/mc-bridges.tsv). */
    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return List.of(this);
    }
}
