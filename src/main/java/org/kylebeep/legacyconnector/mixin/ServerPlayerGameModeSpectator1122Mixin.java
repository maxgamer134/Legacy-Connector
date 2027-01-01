package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_12_2.entity.SpectatorClicks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A spectator looks into the container of a 1.12.2 mod's block ({@link SpectatorClicks1122}). */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeSpectator1122Mixin {
    @Inject(method = "useItemOn", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getMenuProvider(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/MenuProvider;"), require = 0)
    private void legacyconnector$spectatorLooksIn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (SpectatorClicks1122.open(player, level, hit.getBlockPos())) cir.setReturnValue(InteractionResult.SUCCESS);
    }
}
