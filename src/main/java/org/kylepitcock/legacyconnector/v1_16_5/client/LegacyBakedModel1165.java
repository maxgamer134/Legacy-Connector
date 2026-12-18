package org.kylepitcock.legacyconnector.v1_16_5.client;

/**
 * Marks a mod's baked model class that declares a Forge 36 method 1.17 removed ({@code isAmbientOcclusion(state)}, {@code getLayerModels}); the
 * 1.21.1 method the game calls is answered by {@link BlockRender1165}, which calls the model's own method ({@code forward/1.16.5/mc-bridges.tsv}).
 */
public interface LegacyBakedModel1165 {
}
