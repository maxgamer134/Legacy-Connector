package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A mod calls a hook of one of the game's blocks itself (a machine that clicks a door, a watering can that ticks a plant, an arrow that touches a plate)
 * instead of leaving it to the world. The block object it holds is a wrapper without the game's code, so the block standing in the world does it. Shared by all
 * shims; each checks before that the wrapper is the block at the place. {@link NeighbourUpdates#tell} is the same for neighbour changes.
 */
public final class GameBlockCalls {
    private GameBlockCalls() {}

    /** Whether the level may be touched from here: a server's only on its own thread (chunks are generated on others, which must not wait for it). */
    public static boolean reachable(Level level) {
        return level != null && (!(level instanceof ServerLevel server) || server.getServer().isSameThread());
    }

    /** Blocks a click did nothing to in the old versions, and does today (a sign's text, the shape of a wire, a pumpkin to carve). */
    private static boolean clickIsNew(Block block) {
        return block instanceof net.minecraft.world.level.block.SignBlock || block instanceof net.minecraft.world.level.block.RedStoneWireBlock
                || block instanceof net.minecraft.world.level.block.DaylightDetectorBlock || block instanceof net.minecraft.world.level.block.PumpkinBlock;
    }

    /** A right click with what the player holds; whether the block took it. */
    public static boolean use(Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var state = level.getBlockState(pos);
        if (player == null || state.isAir() || clickIsNew(state.getBlock())) return false;
        return PlayerCalls.Asked.clicking(pos, () -> {
            ItemInteractionResult held = state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
            if (held.consumesAction()) return true;
            return held == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && state.useWithoutItem(level, player, hit).consumesAction();
        });
    }

    /** A left click. */
    public static void attack(Level level, BlockPos pos, Player player) {
        if (player != null) level.getBlockState(pos).attack(level, pos, player);
    }

    /** An entity is in the block. */
    public static void touch(Level level, BlockPos pos, Entity entity) {
        if (entity != null) level.getBlockState(pos).entityInside(level, pos, entity);
    }

    /** An entity walks on the block. */
    public static void step(Level level, BlockPos pos, Entity entity) {
        var state = level.getBlockState(pos);
        if (entity != null) state.getBlock().stepOn(level, pos, state, entity);
    }

    /** The old single update: the random tick of a block that has one (growth, which the callers want), else the scheduled one. */
    public static void tick(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return;
        var state = server.getBlockState(pos);
        if (state.isRandomlyTicking()) state.randomTick(server, pos, server.random);
        else state.tick(server, pos, server.random);
    }

    /** The block's particles and sounds, on the client. */
    public static void animate(Level level, BlockPos pos) {
        if (!level.isClientSide) return;
        var state = level.getBlockState(pos);
        state.getBlock().animateTick(state, level, pos, level.random);
    }

    /** A block event: the piston moves, the chest's lid opens. Whether the block took it. */
    public static boolean event(Level level, BlockPos pos, int id, int param) {
        return level.getBlockState(pos).triggerEvent(level, pos, id, param);
    }

    /** What the game does to a block just placed (the other half of a tall plant). */
    public static void placed(Level level, BlockPos pos, LivingEntity placer) {
        var state = level.getBlockState(pos);
        state.getBlock().setPlacedBy(level, pos, state, placer, ItemStack.EMPTY);
    }
}
