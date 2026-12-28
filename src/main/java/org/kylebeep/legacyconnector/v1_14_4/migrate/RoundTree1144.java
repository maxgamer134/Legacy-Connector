package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelSimulatedRW;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Stands in for 1.14's {@code TreeFeature}, the round tree with a single trunk (oak, jungle) that mods made with their own log and leaves
 * ({@code new TreeFeature(deserializer, notify, height, log, leaves, vines)}). Same shape and random draws as 1.14.
 */
public class RoundTree1144 extends TreeFeature1144<NoneFeatureConfiguration> {
    protected final int baseHeight;
    private final boolean addJungleFeatures;
    private final BlockState trunk;
    private final BlockState leaf;

    public RoundTree1144(Function<?, ?> deserializer, boolean notifyBlocks) {
        this(deserializer, notifyBlocks, 4, Blocks.OAK_LOG.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(), false);
    }

    public RoundTree1144(Function<?, ?> deserializer, boolean notifyBlocks, int baseHeight, BlockState trunk, BlockState leaf, boolean addJungleFeatures) {
        super(deserializer, notifyBlocks);
        this.baseHeight = baseHeight;
        this.trunk = trunk;
        this.leaf = leaf;
        this.addJungleFeatures = addJungleFeatures;
    }

    protected int getTreeHeight(Random random) {
        return baseHeight + random.nextInt(3);
    }

    @Override
    public boolean doPlace(Set<BlockPos> logs, LevelSimulatedRW level, Random random, BlockPos pos, BoundingBox box) {
        int height = getTreeHeight(random);
        int top = pos.getY() + height;
        if (pos.getY() <= minHeight(level) || top + 1 > maxHeight(level)) return false;
        for (int y = pos.getY(); y <= top + 1; y++) {
            int width = y == pos.getY() ? 0 : y >= top - 1 ? 2 : 1;
            for (int x = -width; x <= width; x++) {
                for (int z = -width; z <= width; z++) {
                    if (y >= maxHeight(level) || !isFree(level, new BlockPos(pos.getX() + x, y, pos.getZ() + z))) return false;
                }
            }
        }
        if (!isSoil(level, pos.below(), getSapling())) return false;
        setDirtAt(level, pos.below(), pos);
        for (int y = top - 3; y <= top; y++) {
            int down = y - top;
            int radius = 1 - down / 2;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.abs(x) == radius && Math.abs(z) == radius && (random.nextInt(2) == 0 || down == 0)) continue;
                    BlockPos at = new BlockPos(pos.getX() + x, y, pos.getZ() + z);
                    if (isAirOrLeaves(level, at) || isReplaceablePlant(level, at)) setBlock(logs, level, at, leaf, box);
                }
            }
        }
        for (int i = 0; i < height; i++) {
            BlockPos at = pos.above(i);
            if (!isAirOrLeaves(level, at) && !isReplaceablePlant(level, at)) continue;
            setBlock(logs, level, at, trunk, box);
            if (addJungleFeatures && i > 0) {
                vineBeside(level, random, at.west(), VineBlock.EAST);
                vineBeside(level, random, at.east(), VineBlock.WEST);
                vineBeside(level, random, at.north(), VineBlock.SOUTH);
                vineBeside(level, random, at.south(), VineBlock.NORTH);
            }
        }
        if (addJungleFeatures) jungle(level, random, pos, height);
        return true;
    }

    private void vineBeside(LevelSimulatedRW level, Random random, BlockPos at, BooleanProperty side) {
        if (random.nextInt(3) > 0 && isAir(level, at)) addVine(level, at, side);
    }

    private void jungle(LevelSimulatedRW level, Random random, BlockPos pos, int height) {
        int top = pos.getY() + height;
        for (int y = top - 3; y <= top; y++) {
            int radius = 2 - (y - top) / 2;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos at = new BlockPos(pos.getX() + x, y, pos.getZ() + z);
                    if (!isLeaves(level, at)) continue;
                    if (random.nextInt(4) == 0 && isAir(level, at.west())) addHangingVine(level, at.west(), VineBlock.EAST);
                    if (random.nextInt(4) == 0 && isAir(level, at.east())) addHangingVine(level, at.east(), VineBlock.WEST);
                    if (random.nextInt(4) == 0 && isAir(level, at.north())) addHangingVine(level, at.north(), VineBlock.SOUTH);
                    if (random.nextInt(4) == 0 && isAir(level, at.south())) addHangingVine(level, at.south(), VineBlock.NORTH);
                }
            }
        }
        if (random.nextInt(5) != 0 || height <= 5) return;
        for (int i = 0; i < 2; i++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (random.nextInt(4 - i) != 0) continue;
                Direction to = side.getOpposite();
                setBlock(level, pos.offset(to.getStepX(), height - 5 + i, to.getStepZ()),
                        Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, random.nextInt(3)).setValue(CocoaBlock.FACING, side));
            }
        }
    }

    private void addVine(LevelWriter level, BlockPos pos, BooleanProperty side) {
        setBlock(level, pos, Blocks.VINE.defaultBlockState().setValue(side, true));
    }

    private void addHangingVine(LevelSimulatedRW level, BlockPos pos, BooleanProperty side) {
        addVine(level, pos, side);
        BlockPos at = pos.below();
        for (int left = 4; left > 0 && isAir(level, at); left--) {
            addVine(level, at, side);
            at = at.below();
        }
    }

    private static int minHeight(LevelSimulatedRW level) {
        return level instanceof net.minecraft.world.level.LevelHeightAccessor heights ? heights.getMinY() : 0;
    }
}
