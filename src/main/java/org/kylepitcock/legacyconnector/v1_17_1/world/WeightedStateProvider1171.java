package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider;

/**
 * Forward stage A2 (1.17.1 to 1.18.2): 1.16/1.17's mutable {@code WeightedStateProvider} (1.16 {@code WeightedBlockStateProvider}), built empty and filled
 * with {@code add(state, weight)} ({@code forward/1.17.1/mc-calls.tsv}). 1.18 builds it once from a {@code SimpleWeightedRandomList}; this is a 1.21.1
 * weighted state provider (same type, placed wherever one is taken) that keeps the entries added after construction and picks from them. Mods chain
 * {@code new WeightedStateProvider().add(a, 1).add(b, 2)} or call {@code add} on a kept instance; both fill this object.
 */
public final class WeightedStateProvider1171 extends WeightedStateProvider {
    private final SimpleWeightedRandomList.Builder<BlockState> entries = SimpleWeightedRandomList.builder();
    private volatile SimpleWeightedRandomList<BlockState> list = SimpleWeightedRandomList.empty();

    private WeightedStateProvider1171() {
        super(SimpleWeightedRandomList.<BlockState>empty());
    }

    /** {@code new WeightedStateProvider()} (1.16/1.17). */
    public static WeightedStateProvider create() {
        return new WeightedStateProvider1171();
    }

    /** {@code provider.add(state, weight)} (1.16 {@code addWeightedBlockstate}): adds the entry, answers the provider. */
    public static WeightedStateProvider add(WeightedStateProvider provider, BlockState state, int weight) {
        if (provider instanceof WeightedStateProvider1171 own) {
            synchronized (own.entries) {
                own.entries.add(state, weight);
                own.list = own.entries.build();
                // the game's own list too, which its codec writes (the provider is written as data with the biome or feature it is in)
                ((WeightedStateProvider) own).weightedList = own.list;
            }
            return own;
        }
        // a provider built the 1.18 way is immutable: it stays as it is
        return provider;
    }

    @Override
    public BlockState getState(RandomSource random, BlockPos pos) {
        // 1.16 threw on an empty list; worldgen keeps going with air instead
        return list.getRandomValue(random).orElse(Blocks.AIR.defaultBlockState());
    }
}
