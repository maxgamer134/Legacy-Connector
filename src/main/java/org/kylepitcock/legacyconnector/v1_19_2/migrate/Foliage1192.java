package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;

/**
 * Forward stage C (1.19.2 -> 1.20.1): a foliage placer placed its leaves through a {@code BiConsumer<BlockPos, BlockState>} until 1.19.3 made it a
 * {@link FoliagePlacer.FoliageSetter} (which also answers whether a position was set). A mod's placer keeps its old {@code createFoliage} (a bridge,
 * {@code mc-bridges.tsv}, hands it the setter as a consumer) and its old calls of {@code placeLeavesRow} / {@code tryPlaceLeaf} ({@code mc-calls.tsv}) get
 * the setter back. Without it a tree of such a placer failed its chunk's features (AbstractMethodError) and the server start waited on that chunk.
 */
public final class Foliage1192 {
    private Foliage1192() {}

    /** The 1.19.2 consumer for a 1.21.1 setter. */
    public static BiConsumer<BlockPos, BlockState> consumer(FoliagePlacer.FoliageSetter setter) {
        return setter == null ? null : new SetterConsumer(setter);
    }

    /** The 1.21.1 setter for a 1.19.2 consumer: the setter it stands for, or one that remembers what it set. */
    @SuppressWarnings("unchecked")
    public static FoliagePlacer.FoliageSetter setter(BiConsumer<?, ?> consumer) {
        if (consumer == null) return null;
        if (consumer instanceof SetterConsumer s) return s.setter;
        BiConsumer<BlockPos, BlockState> c = (BiConsumer<BlockPos, BlockState>) consumer;
        Set<BlockPos> placed = new HashSet<>();
        return new FoliagePlacer.FoliageSetter() {
            @Override
            public void set(BlockPos pos, BlockState state) {
                placed.add(pos.immutable());
                c.accept(pos, state);
            }

            @Override
            public boolean isSet(BlockPos pos) {
                return placed.contains(pos);
            }
        };
    }

    /** 1.19.2 {@code FoliagePlacer.tryPlaceLeaf(level, consumer, random, config, pos)} (void then; 1.21.1's is protected and answers whether it placed). */
    public static void tryPlaceLeaf(LevelSimulatedReader level, BiConsumer<?, ?> consumer, RandomSource random, TreeConfiguration config, BlockPos pos) {
        try {
            TRY_PLACE_LEAF.invoke(null, level, setter(consumer), random, config, pos);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    private static final Method TRY_PLACE_LEAF = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(FoliagePlacer.class, "tryPlaceLeaf",
            LevelSimulatedReader.class, FoliagePlacer.FoliageSetter.class, RandomSource.class, TreeConfiguration.class, BlockPos.class);

    private record SetterConsumer(FoliagePlacer.FoliageSetter setter) implements BiConsumer<BlockPos, BlockState> {
        @Override
        public void accept(BlockPos pos, BlockState state) {
            setter.set(pos, state);
        }
    }
}
