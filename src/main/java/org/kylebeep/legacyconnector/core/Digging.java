package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;

/**
 * Block breaking as the managers of 1.7.10 ({@code ItemInWorldManager}) and 1.12.2 ({@code PlayerInteractionManager}) did it when a mod called them. The
 * reach was the packet handler's to check, so a mod's fake player digs from wherever it stands; the game mode of today refuses a block out of reach
 * itself. Only the start posts an event.
 */
public final class Digging {
    private Digging() {}

    /** {@code onBlockClicked}: creative players break the block at once, others start on it. */
    public static void start(ServerPlayer player, BlockPos pos, Direction face) {
        if (player.canInteractWithBlock(pos, 1.0D)) {
            player.gameMode.handleBlockBreakAction(pos, Action.START_DESTROY_BLOCK, face, player.level().getMaxBuildHeight(), 0);
            return;
        }
        var event = CommonHooks.onLeftClickBlock(player, pos, face, Action.START_DESTROY_BLOCK);
        if (event.isCanceled()) return;
        if (player.gameMode.isCreative()) {
            player.gameMode.destroyBlock(pos);
            return;
        }
        var level = player.serverLevel();
        if (player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())) return;
        DiggingState.write(player, DiggingState.START_TICK, DiggingState.read(player, DiggingState.TICKS, 0));
        var state = level.getBlockState(pos);
        float progress = 1.0F;
        if (!state.isAir()) {
            if (event.getUseBlock() != TriState.FALSE) state.attack(level, pos, player);
            progress = state.getDestroyProgress(player, level, pos);
        }
        if (event.getUseItem() == TriState.FALSE) return;
        if (!state.isAir() && progress >= 1.0F) {
            player.gameMode.destroyBlock(pos);
            return;
        }
        int stage = (int) (progress * 10.0F);
        DiggingState.write(player, DiggingState.DESTROYING, true);
        DiggingState.write(player, DiggingState.POS, pos.immutable());
        level.destroyBlockProgress(player.getId(), pos, stage);
        DiggingState.write(player, DiggingState.SENT_STAGE, stage);
    }

    /**
     * {@code uncheckedTryHarvestBlock} / {@code blockRemoving}, the end of the digging: only for the block it was started on. With 0.7 of the work done the
     * block breaks now, else the game mode's tick finishes it.
     */
    public static void finish(ServerPlayer player, BlockPos pos) {
        if (!pos.equals(DiggingState.read(player, DiggingState.POS, BlockPos.ZERO))) return;
        var level = player.serverLevel();
        var state = level.getBlockState(pos);
        if (state.isAir()) return;
        int start = (Integer) DiggingState.read(player, DiggingState.START_TICK, 0);
        int ticks = (Integer) DiggingState.read(player, DiggingState.TICKS, 0) - start;
        if (state.getDestroyProgress(player, level, pos) * (float) (ticks + 1) >= 0.7F) {
            DiggingState.write(player, DiggingState.DESTROYING, false);
            level.destroyBlockProgress(player.getId(), pos, -1);
            player.gameMode.destroyBlock(pos);
        } else if (!(Boolean) DiggingState.read(player, DiggingState.FINISHED, false)) {
            DiggingState.write(player, DiggingState.DESTROYING, false);
            DiggingState.write(player, DiggingState.FINISHED, true);
            DiggingState.write(player, DiggingState.FINISHED_POS, pos.immutable());
            DiggingState.write(player, DiggingState.FINISHED_TICK, start);
        }
    }

    /** {@code cancelDestroyingBlock}: the digging stops, and the cracks leave the block it was started on. */
    public static void cancel(ServerPlayer player) {
        DiggingState.write(player, DiggingState.DESTROYING, false);
        player.serverLevel().destroyBlockProgress(player.getId(), (BlockPos) DiggingState.read(player, DiggingState.POS, BlockPos.ZERO), -1);
    }
}
