package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.worldgen.RegionChunks;

/**
 * What a stand-in block (one 1.12.2 never had: a later block of the game, a modern mod's) answers where old mods ask the block itself. The plain
 * {@code Block} answers are "no tool", "no name" and "no power"; the block of the game that it stands for knows better.
 */
public final class LaterAnswers1122 {
    private LaterAnswers1122() {
    }

    /** The modern block of a stand-in; null for every other block. */
    public static net.minecraft.world.level.block.Block of(Block legacy) {
        return legacy instanceof Vanilla1122.StandIn && legacy.mcc$vanilla == null
                && legacy.mcc$modern instanceof net.minecraft.world.level.block.Block modern ? modern : null;
    }

    /** The redstone power the state at the position gives out of the side (old and modern sides point the same way). */
    public static int power(net.minecraft.world.level.block.Block modern, IBlockAccess world, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side,
            boolean strong) {
        var direction = side == null ? null : net.minecraft.core.Direction.byName(side.getName());
        if (direction == null) return 0;
        try {
            var p = modern(pos);
            var access = access(world, p);
            BlockState state = at(modern, access, p);
            if (!state.isSignalSource()) return 0;
            var getter = access == null ? net.minecraft.world.level.EmptyBlockGetter.INSTANCE : access;
            return strong ? state.getDirectSignal(getter, p, direction) : state.getSignal(getter, p, direction);
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** What a comparator reads of the block at the position. */
    public static int comparator(net.minecraft.world.level.block.Block modern, World world, BlockPos pos) {
        try {
            var p = modern(pos);
            if (!(access(world, p) instanceof net.minecraft.world.level.Level level)) return 0;
            BlockState state = at(modern, level, p);
            return state.hasAnalogOutputSignal() ? state.getAnalogOutputSignal(level, p) : 0;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static net.minecraft.core.BlockPos modern(BlockPos pos) {
        return pos == null ? net.minecraft.core.BlockPos.ZERO : new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    /** The world to ask at the position; null without one, or where generation has no chunk for it. */
    private static net.minecraft.world.level.LevelAccessor access(IBlockAccess world, net.minecraft.core.BlockPos pos) {
        var access = world instanceof World w ? w.mcc$access() : null;
        return access == null || RegionChunks.outOfReach(access, pos.getX(), pos.getZ()) ? null : access;
    }

    /** The state at the position if the block stands there, else its usual one. */
    private static BlockState at(net.minecraft.world.level.block.Block modern, net.minecraft.world.level.BlockGetter world, net.minecraft.core.BlockPos pos) {
        BlockState there = world == null ? null : world.getBlockState(pos);
        return there != null && there.is(modern) ? there : modern.defaultBlockState();
    }

    /**
     * The box of the state at the position, relative to the block: the outline, or what one runs into. Empty when there is none; null when the
     * shape could not be asked.
     */
    public static Optional<AxisAlignedBB> box(net.minecraft.world.level.block.Block modern, IBlockAccess world, BlockPos pos, boolean collision) {
        try {
            var p = modern(pos);
            var access = access(world, p);
            BlockState state = at(modern, access, p);
            var getter = access == null ? net.minecraft.world.level.EmptyBlockGetter.INSTANCE : access;
            var shape = collision ? state.getCollisionShape(getter, p) : state.getShape(getter, p);
            if (shape.isEmpty()) return Optional.empty();
            var b = shape.bounds();
            return Optional.of(new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** {@code pickaxe}, {@code axe} or {@code shovel} by the block's mineable tag, else null. */
    public static String tool(net.minecraft.world.level.block.Block modern) {
        BlockState state = modern.defaultBlockState();
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return "pickaxe";
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return "axe";
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return "shovel";
        return null;
    }

    /** The harvest level of 1.12.2 for a block with a tool: 3 diamond, 2 iron, 1 stone, 0 any; -1 without a tool. */
    public static int level(net.minecraft.world.level.block.Block modern) {
        if (tool(modern) == null) return -1;
        BlockState state = modern.defaultBlockState();
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) return 2;
        return state.is(BlockTags.NEEDS_STONE_TOOL) ? 1 : 0;
    }
}
