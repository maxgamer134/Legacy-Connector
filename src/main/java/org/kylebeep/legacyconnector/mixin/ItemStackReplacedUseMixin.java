package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_6_4.bridge.ReplacedItemUse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A right click with a game item that a mod of 1.6.4 or older replaced runs the mod's item ({@link ReplacedItemUse}). Nothing happens without such a mod. */
@Mixin(ItemStack.class)
public abstract class ItemStackReplacedUseMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$replacedUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> result) {
        var used = ReplacedItemUse.use((ItemStack) (Object) this, level, player, hand);
        if (used != null) result.setReturnValue(used);
    }

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$replacedUseOn(UseOnContext at, CallbackInfoReturnable<InteractionResult> result) {
        var used = ReplacedItemUse.useOn((ItemStack) (Object) this, at);
        if (used != null) result.setReturnValue(used);
    }
}
