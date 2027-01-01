package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers;

/**
 * 1.14's block activation answered a boolean ({@code Block.use(...)} and {@code BlockState.use(...)}: {@code true} = handled); 1.15 answers an
 * {@code InteractionResult}. A 1.14.4 override is bridged straight to 1.21.1's {@code useItemOn} (forward/1.14.4/mc-bridges.tsv, result through
 * {@link #toItemResult}): an intermediate 1.15-shaped method would make the marked super call of the bridge name a method the game no longer has. Calls of
 * the old methods come here (forward/1.14.4/mc-calls.tsv).
 */
public final class Use1144 {
    private Use1144() {}

    /** The 1.21.1 item-on-block result of a 1.14 answer: handled is a success, not handled leaves the click to the item ({@link BridgeHelpers#toItemResult}). */
    public static net.minecraft.world.ItemInteractionResult toItemResult(boolean handled) {
        return handled ? net.minecraft.world.ItemInteractionResult.SUCCESS : net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    /** {@code state.use(level, player, hand, hit)} with 1.14's boolean answer: the whole 1.21.1 interaction (item on block, then the block alone). */
    public static boolean stateUse(BlockBehaviour.BlockStateBase state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        return BridgeHelpers.use(state, level, player, hand, hit).consumesAction();
    }

    /** {@code block.use(state, level, pos, player, hand, hit)} called on a block (not a super call), which need not be the state's. */
    public static boolean blockUse(Object block, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BridgeHelpers.blockUse((BlockBehaviour) block, state, level, pos, player, hand, hit).consumesAction();
    }

    /** {@code super.use(...)} of a block whose parent is Minecraft's: what that parent does with a click ({@link BridgeHelpers#superUse}). */
    public static boolean superBlockUse(Object block, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BridgeHelpers.superUse(block, "use(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Z",
                state, level, pos, player, hand, hit).consumesAction();
    }
}
