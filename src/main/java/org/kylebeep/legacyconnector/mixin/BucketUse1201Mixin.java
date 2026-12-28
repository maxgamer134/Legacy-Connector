package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionHand;
import legacyconnector.v1_21_1.net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1 asked {@code ForgeEventFactory.onBucketUse} (its {@code FillBucketEvent}) right after a bucket found the block it points at; NeoForge 1.21.1
 * has no such event. Asked at the same point, so 1.20.1 mods' bucket handlers (filling from their own blocks, cancelling) act on vanilla buckets again.
 */
@Mixin(BucketItem.class)
public abstract class BucketUse1201Mixin {
    @Inject(method = "use", at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/item/BucketItem;getPlayerPOVHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/ClipContext$Fluid;)Lnet/minecraft/world/phys/BlockHitResult;"),
            cancellable = true)
    private void legacyconnector$fillBucketEvent(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir,
            @Local ItemStack stack, @Local BlockHitResult hit) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) return;
        InteractionResultHolder<ItemStack> ret = legacyconnector.v1_20_1.ForgeApiTail1201.onBucketUse(player, level, stack, hit);
        if (ret != null) cir.setReturnValue(ret);
    }
}
