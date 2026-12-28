package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.List;
import java.util.Random;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;

/**
 * Marks a mod's baked model class that declares Forge 36/40's {@code getQuads(state, side, rand, data)}; the 1.21.1 method the game (and Sodium)
 * calls once per render type is answered by {@link Render1182#getQuads(Object, BlockState, Direction, net.minecraft.util.RandomSource, Object,
 * net.minecraft.client.renderer.rendertype.RenderType)}, which calls this one with that render type as the current layer ({@code forward/1.18.2/mc-bridges.tsv}).
 */
public interface LegacyQuads1182 {
    List<BakedQuad> getQuads(BlockState state, Direction side, Random random, ModelData data);
}
