package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.kylebeep.legacyconnector.core.BlockClickOnce;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A 1.7.10 handler that refused the clicked block also kept the held item from it ({@link BlockClickOnce#refuseItem}). */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerItemRefusedMixin {
    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult legacyconnector$notOnARefusedBlock(ItemStack stack, UseOnContext context, Operation<InteractionResult> original) {
        if (context.getPlayer() != null && BlockClickOnce.itemRefused(context.getPlayer(), context.getClickedPos())) {
            if (context.getPlayer() instanceof ServerPlayer player) BlockClickOnce.giveBack(player, context.getHand());
            return InteractionResult.PASS;
        }
        return original.call(stack, context);
    }
}
