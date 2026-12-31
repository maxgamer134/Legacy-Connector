package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SneakBypass1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.12.2 items are asked {@code doesSneakBypassUse} at every click on a block ({@link SneakBypass1122}), where the game asks for a sneaking player. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerSneakBypass1122Mixin {
    @Inject(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"), require = 0)
    private void legacyconnector$askItems(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        SneakBypass1122.ask(player, level, hit.getBlockPos());
    }
}
