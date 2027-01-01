package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.player.Player;

/**
 * Forge 36's {@code IForgeBlockState} and {@code IForgeBlock} methods that 1.17 to 1.21.1 renamed, reshaped or dropped, called on a block state or a
 * block (forward stage A1). Calls only: a 1.16 override that NeoForge should reach gets a bridge row (forward/1.16.5/mc-bridges.tsv).
 */
public final class Blocks1165 {
    private Blocks1165() {}

    // ---- block state calls --------------------------------------------------------------------------------------------------------------------

    /** {@code state.getExpDrop(level, pos, fortune, silkTouch)}: the block asked with a tool carrying those levels ({@code GapCompat.expDrop}). */
    public static int expDrop(BlockState state, LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.GapCompat.expDrop(state.getBlock(), state, level, pos, fortune, silkTouch);
    }

    /** {@code state.getPickBlock(hit, world, pos, player)}: {@code getCloneItemStack}, which takes a level reader. */
    public static ItemStack pickBlock(BlockState state, HitResult hit, BlockGetter level, BlockPos pos, Player player) {
        if (level instanceof LevelReader reader) return state.getCloneItemStack(hit, reader, pos, player);
        return new ItemStack(state.getBlock());
    }

    /** {@code state.createTileEntity(world)}: the block's own block entity, at the origin until the level places it (as Forge 36 built it). */
    public static BlockEntity createTileEntity(BlockState state, BlockGetter level) {
        return state.getBlock() instanceof EntityBlock entity ? BlockEntity1165.in(level, () -> entity.newBlockEntity(BlockPos.ZERO, state)) : null;
    }

    /** {@code state.hasTileEntity()} on a block: Forge 36's question, 1.17's {@code EntityBlock}. */
    public static boolean isEntityBlock(Block block) {
        return block instanceof EntityBlock;
    }

    /** {@code state.canBeReplacedByLeaves(world, pos)}: the block's own 1.16 override, else what a tree may grow its leaves into (the tag, air). */
    public static boolean canBeReplacedByLeaves(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getBlock() instanceof Hooks1165.LeavesReplaceable own) return own.canBeReplacedByLeaves(state, level, pos);
        return leavesDefault(state);
    }

    /** {@code state.canBeReplacedByLogs(world, pos)}: the block's own 1.16 override, else Forge 36's answer (leaves and the ground a trunk grows through too). */
    public static boolean canBeReplacedByLogs(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getBlock() instanceof Hooks1165.LogsReplaceable own) return own.canBeReplacedByLogs(state, level, pos);
        return logsDefault(state);
    }

    private static boolean leavesDefault(BlockState state) {
        return state.isAir() || state.is(BlockTags.REPLACEABLE_BY_TREES);
    }

    private static boolean logsDefault(BlockState state) {
        return leavesDefault(state) || state.is(BlockTags.LEAVES) || state.is(BlockTags.DIRT);
    }

    /** Block forms of the two (a call on a block). */
    public static boolean canBeReplacedByLeaves(Block block, BlockState state, LevelReader level, BlockPos pos) {
        if (block instanceof Hooks1165.LeavesReplaceable own) return own.canBeReplacedByLeaves(state, level, pos);
        return leavesDefault(state);
    }

    public static boolean canBeReplacedByLogs(Block block, BlockState state, LevelReader level, BlockPos pos) {
        if (block instanceof Hooks1165.LogsReplaceable own) return own.canBeReplacedByLogs(state, level, pos);
        return logsDefault(state);
    }

    /** {@code super.canBeReplacedByLeaves(...)} / {@code super.canBeReplacedByLogs(...)} inside an override: Forge 36's defaults. */
    public static boolean canBeReplacedByLeavesDefault(Block block, BlockState state, LevelReader level, BlockPos pos) {
        return leavesDefault(state);
    }

    public static boolean canBeReplacedByLogsDefault(Block block, BlockState state, LevelReader level, BlockPos pos) {
        return logsDefault(state);
    }

    /** {@code state.canConnectRedstone(world, pos, side)}: NeoForge keeps it on the block only. */
    public static boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getBlock().canConnectRedstone(state, level, pos, side);
    }

    /** {@code state.getAiPathNodeType(world, pos)}: the path type without a mob. */
    public static PathType pathType(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getBlockPathType(level, pos, null);
    }

    /** {@code state.canCreatureSpawn(world, pos, placement, type)}: the block's own 1.16 override, else Forge 36's default, the state's spawn predicate. */
    public static boolean canCreatureSpawn(BlockState state, LevelReader level, BlockPos pos, SpawnPlacementType placement, EntityType<?> type) {
        return canCreatureSpawn(state.getBlock(), state, level, pos, placement, type);
    }

    /** {@code block.canCreatureSpawn(state, world, pos, placement, type)}: the block's own 1.16 override, else the state's spawn predicate. */
    public static boolean canCreatureSpawn(Block block, BlockState state, BlockGetter level, BlockPos pos, SpawnPlacementType placement, EntityType<?> type) {
        if (block instanceof Hooks1165.CreatureSpawn own) return own.canCreatureSpawn(state, level, pos, placement, type);
        return state.isValidSpawn(level, pos, type);
    }

    /** {@code super.canCreatureSpawn(...)} inside an override: Forge 36's default, the state's spawn predicate. */
    public static boolean canCreatureSpawnDefault(Block block, BlockState state, BlockGetter level, BlockPos pos, SpawnPlacementType placement, EntityType<?> type) {
        return state.isValidSpawn(level, pos, type);
    }

    // ---- block calls --------------------------------------------------------------------------------------------------------------------------

    /** {@code block.getExpDrop(state, world, pos, fortune, silkTouch)}: as {@link #expDrop(BlockState, LevelReader, BlockPos, int, int)}. */
    public static int expDrop(Block block, BlockState state, LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.GapCompat.expDrop(block, state, level, pos, fortune, silkTouch);
    }

    /** {@code super.getExpDrop(state, world, pos, fortune, silkTouch)}: Forge 36's answer of the game class above (ores and spawners drop some, other blocks none). */
    public static int expDropDefault(Block block, BlockState state, LevelReader level, BlockPos pos, int fortune, int silkTouch) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.GapCompat.expDropAbove(block, state, level, pos, fortune, silkTouch);
    }

    /** {@code Block.shouldRenderFace(state, world, pos, face)}: 1.18 gave it the neighbour's position. */
    public static boolean shouldRenderFace(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return Block.shouldRenderFace(state, level, pos, face, pos.relative(face));
    }

    /** {@code Block.isExceptionForConnection(block)}: 1.19 asks with a state. */
    public static boolean isExceptionForConnection(Block block) {
        return Block.isExceptionForConnection(block.defaultBlockState());
    }

    /** {@code block.onPlantGrow(state, world, pos, source)}: Forge 36 turned grass into dirt under a growing plant; 1.18 dropped the hook. */
    public static void onPlantGrow(Block block, BlockState state, LevelAccessor level, BlockPos pos, BlockPos source) {
        if (state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || state.is(net.minecraft.world.level.block.Blocks.FARMLAND)
                || state.is(net.minecraft.world.level.block.Blocks.MYCELIUM) || state.is(net.minecraft.world.level.block.Blocks.PODZOL)) {
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        }
    }

    /** {@code block.spawnAfterBreak(state, level, pos, tool)}: 1.19 added whether experience drops (yes, as before). */
    public static void spawnAfterBreak(Block block, BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, ItemStack tool) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.BlockCalls1201.spawnAfterBreak(block, state, level, pos, tool, true);
    }

    /** The experience flag {@code super.spawnAfterBreak(...)} gains (1.19): experience drops, as in 1.16. */
    public static boolean dropExperience() {
        return true;
    }

    /**
     * {@code block.getOffsetType()}: 1.20 keeps only the offset function. {@code XYZ} is the only offset that moves a block up or down (by up to 0.2, from
     * the position's hash), so the function is asked at a few positions: a vertical move at any of them is {@code XYZ}, else {@code XZ}. The function
     * itself, not the state's {@code getOffset}: a mod's hook in that method asks for the offset type and would never come to an end.
     */
    public static net.minecraft.world.level.block.state.BlockBehaviour.OffsetType offsetType(Block block) {
        BlockState state = block.defaultBlockState();
        var offset = state.offsetFunction;
        if (offset == null) return net.minecraft.world.level.block.state.BlockBehaviour.OffsetType.NONE;
        try {
            for (int i = 0; i < 16; i++) {
                if (offset.evaluate(state, net.minecraft.world.level.EmptyBlockGetter.INSTANCE, new BlockPos(i * 7, 64, i * 13)).y != 0) {
                    return net.minecraft.world.level.block.state.BlockBehaviour.OffsetType.XYZ;
                }
            }
        } catch (RuntimeException e) {
            // an offset function that needs a world: horizontal, as nearly every offset block is
        }
        return net.minecraft.world.level.block.state.BlockBehaviour.OffsetType.XZ;
    }

    /** {@code block.isPossibleToRespawnInThis()}: 1.20 asks with a state. */
    public static boolean isPossibleToRespawnInThis(Block block) {
        return block.isPossibleToRespawnInThis(block.defaultBlockState());
    }

    /** {@code super.isPossibleToRespawnInThis()}: the game's own rule, not the override that calls it. */
    public static boolean superPossibleToRespawnInThis(Block block) {
        var state = block.defaultBlockState();
        return !state.isSolid() && !state.liquid();
    }
}
