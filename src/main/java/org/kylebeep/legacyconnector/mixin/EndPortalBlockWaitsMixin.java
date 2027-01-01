package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.core.entity.EndPortalAsks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The End platform and the respawn anchor's charge wait until the entity in the portal is let go ({@link EndPortalAsks}). Applied after
 * {@code EndPortalBlockEndPlatformLegacy1201Mixin}, so that its platform waits too.
 */
@Mixin(EndPortalBlock.class)
public abstract class EndPortalBlockWaitsMixin {
    /** The way out of the End through the credits: an old mod is asked first and may keep the player, who is asked again in the next tick. */
    @WrapOperation(method = "entityInside", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;showEndCredits()V"))
    private void legacyconnector$creditsAsk(ServerPlayer player, Operation<Void> original) {
        if (EndPortalAsks.mayLeaveEnd(player)) original.call(player);
    }

    @WrapOperation(method = "getPortalDestination", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/EndPlatformFeature;createEndPlatform(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Z)V"))
    private void legacyconnector$platformWaits(ServerLevelAccessor level, BlockPos pos, boolean dropBlocks, Operation<Void> original,
            @Local(argsOnly = true) Entity entity) {
        if (!EndPortalAsks.later(entity, EndPortalAsks.Change.PLATFORM)) original.call(level, pos, dropBlocks);
    }

    @WrapOperation(method = "getPortalDestination", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;findRespawnPositionAndUseSpawnBlock(ZLnet/minecraft/world/level/portal/DimensionTransition$PostDimensionTransition;)"
                    + "Lnet/minecraft/world/level/portal/DimensionTransition;"))
    private DimensionTransition legacyconnector$chargeWaits(ServerPlayer player, boolean keep, DimensionTransition.PostDimensionTransition after,
            Operation<DimensionTransition> original) {
        ServerLevel level = player.server.getLevel(player.getRespawnDimension());
        BlockPos pos = player.getRespawnPosition();
        boolean anchor = level != null && pos != null && !player.isRespawnForced() && level.getBlockState(pos).getBlock() instanceof RespawnAnchorBlock;
        return EndPortalAsks.wayOut(player, keep, anchor, k -> original.call(player, k, after));
    }
}
