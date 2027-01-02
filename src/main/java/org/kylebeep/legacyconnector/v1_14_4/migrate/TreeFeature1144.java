package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelSimulatedRW;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Worldgen1152;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;

/**
 * Stands in for 1.14's {@code AbstractTreeFeature}, the base of every tree written in code (1.15 made trees configurations of trunk and foliage placers).
 * A mod's tree implements {@link #doPlace}: it sets its blocks and collects its logs; the leaves then get their distance to the nearest log, as 1.14 did
 * after every tree. Saplings that answer such a tree are {@link Trees1144}.
 */
public abstract class TreeFeature1144<T extends FeatureConfiguration> extends Feature<T> {
    /** 1.14's {@code doUpdate} (notify the neighbours), which a mod's own block writing reads. */
    protected final boolean doUpdate;
    /** Forge 28's sapling of the tree: what the soil has to carry. */
    protected IPlantable sapling = Blocks.OAK_SAPLING instanceof IPlantable p ? p : null;

    @SuppressWarnings("unchecked")
    public TreeFeature1144(Function<?, ?> deserializer, boolean notifyBlocks) {
        super((Codec<T>) Worldgen1152.codec(deserializer));
        this.doUpdate = notifyBlocks;
    }

    protected abstract boolean doPlace(Set<BlockPos> logs, LevelSimulatedRW level, Random random, BlockPos pos, BoundingBox box);

    @Override
    public boolean place(FeaturePlaceContext<T> context) {
        return grow(context.level(), Random1182.random(context.random()), context.origin());
    }

    /** 1.14's {@code tree.place(level, generator, random, pos, config)}: a tree reads no configuration. */
    public boolean place(LevelAccessor level, ChunkGenerator generator, Random random, BlockPos pos, FeatureConfiguration config) {
        return grow(level, random, pos);
    }

    boolean grow(LevelAccessor level, Random random, BlockPos pos) {
        Set<BlockPos> logs = new HashSet<>();
        boolean grown = doPlace(logs, level, random, pos, new BoundingBox(pos));
        leafDistances(level, logs);
        return grown;
    }

    /** Leaves around the logs get their distance (1 to 6 blocks through leaves), so they do not decay. */
    private void leafDistances(LevelAccessor level, Set<BlockPos> logs) {
        Set<BlockPos> seen = new HashSet<>(logs);
        List<BlockPos> ring = new ArrayList<>(logs);
        for (int distance = 1; distance < 7 && !ring.isEmpty(); distance++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos from : ring) {
                for (Direction side : Direction.values()) {
                    BlockPos at = from.relative(side);
                    if (seen.contains(at)) continue;
                    BlockState state = level.getBlockState(at);
                    if (!state.hasProperty(BlockStateProperties.DISTANCE)) continue;
                    seen.add(at);
                    if (state.getValue(BlockStateProperties.DISTANCE) > distance) {
                        setBlockKnownShape(level, at, state.setValue(BlockStateProperties.DISTANCE, distance));
                    }
                    next.add(at);
                }
            }
            ring = next;
        }
    }

    // ---- what a tree may grow through and stand on

    public static boolean isFree(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT) || s.is(BlockTags.LOGS)
                || s.is(BlockTags.SAPLINGS) || s.is(Blocks.VINE));
    }

    public static boolean isAir(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, BlockState::isAir);
    }

    /** 1.14: dirt without grass and mycelium. */
    public static boolean isDirt(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.is(BlockTags.DIRT) && !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.MYCELIUM));
    }

    public static boolean isFluidWater(LevelSimulatedReader level, BlockPos pos) {
        return level.isFluidAtPosition(pos, f -> f.is(FluidTags.WATER));
    }

    public static boolean isBlockWater(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.is(Blocks.WATER));
    }

    public static boolean isLeaves(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.is(BlockTags.LEAVES));
    }

    public static boolean isAirOrLeaves(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.isAir() || s.is(BlockTags.LEAVES));
    }

    public static boolean isGrassOrDirt(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.is(BlockTags.DIRT));
    }

    public static boolean isGrassOrDirtOrFarmland(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> s.is(BlockTags.DIRT) || s.is(Blocks.FARMLAND));
    }

    /** 1.14's replaceable plant material: grass, ferns, vines, tall plants. */
    public static boolean isReplaceablePlant(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, s -> !s.isAir() && s.getFluidState().isEmpty() && s.canBeReplaced() && !s.is(BlockTags.FIRE) && !s.is(Blocks.SNOW)
                && !s.is(Blocks.STRUCTURE_VOID) && !s.is(Blocks.LIGHT));
    }

    /** Forge 28: whether the block carries the sapling. */
    public static boolean isSoil(LevelSimulatedReader level, BlockPos pos, IPlantable sapling) {
        if (!(level instanceof BlockGetter getter) || sapling == null) return isGrassOrDirt(level, pos);
        return level.isStateAtPosition(pos, s -> MiddleCompat.stateCanSustainPlant(s, getter, pos, Direction.UP, sapling));
    }

    /** Forge 28: soil for the sapling, or farmland. */
    public static boolean isSoilOrFarm(LevelSimulatedReader level, BlockPos pos, IPlantable sapling) {
        return isSoil(level, pos, sapling) || level.isStateAtPosition(pos, s -> s.is(Blocks.FARMLAND));
    }

    public IPlantable getSapling() {
        return sapling;
    }

    public TreeFeature1144<T> setSapling(IPlantable sapling) {
        this.sapling = sapling;
        return this;
    }

    // ---- setting blocks

    public void setDirtAt(LevelSimulatedRW level, BlockPos pos) {
        if (!isDirt(level, pos)) setBlock(level, pos, Blocks.DIRT.defaultBlockState());
    }

    /** Forge 28: the ground under a tree that grew from {@code origin}. */
    public void setDirtAt(LevelSimulatedRW level, BlockPos pos, BlockPos origin) {
        setDirtAt(level, pos);
    }

    @Override
    public void setBlock(LevelWriter level, BlockPos pos, BlockState state) {
        setBlockKnownShape(level, pos, state);
    }

    public final void setBlock(Set<BlockPos> logs, LevelWriter level, BlockPos pos, BlockState state, BoundingBox box) {
        setBlockKnownShape(level, pos, state);
        box.encapsulate(new BoundingBox(pos));
        if (state.is(BlockTags.LOGS)) logs.add(pos.immutable());
    }

    private void setBlockKnownShape(LevelWriter level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, doUpdate ? Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Forge 28's {@code reader.getMaxHeight()} of a world a feature writes to. */
    public static int maxHeight(LevelSimulatedRW level) {
        return level instanceof LevelReader reader ? org.kylebeep.legacyconnector.v1_15_2.migrate.Dims1152.maxHeight(reader) : 256;
    }
}
