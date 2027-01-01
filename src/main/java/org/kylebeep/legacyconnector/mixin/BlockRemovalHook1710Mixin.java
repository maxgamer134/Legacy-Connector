package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBreaking;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesBreaking}): the start and the end of 1.7.10's {@code ItemInWorldManager.removeBlock} and both sides of the
 * {@code harvestBlock} in {@code tryHarvestBlock}. Applied only when a coremod hooks one of the two ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(value = ServerPlayerGameMode.class, priority = 1100)
public abstract class BlockRemovalHook1710Mixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;removeBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z"), require = 0)
    private boolean legacyconnector$coremodRemoval(ServerPlayerGameMode mode, BlockPos pos, BlockState state, boolean harvest, Operation<Boolean> original) {
        return CoremodSitesBreaking.removing(player, level, pos, () -> original.call(mode, pos, state, harvest));
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 0)
    private void legacyconnector$coremodHarvest(Block block, Level level, Player player, BlockPos pos, BlockState state, BlockEntity tile, ItemStack tool, Operation<Void> original) {
        CoremodSitesBreaking.harvesting(() -> original.call(block, level, player, pos, state, tile, tool));
    }
}
