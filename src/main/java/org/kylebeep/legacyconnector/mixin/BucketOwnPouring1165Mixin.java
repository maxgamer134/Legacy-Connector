package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Buckets1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bucket of an old mod that pours in its own way is asked ({@link Buckets1165}); its super call comes without a stack and is the game's pouring. */
@Mixin(BucketItem.class)
public abstract class BucketOwnPouring1165Mixin {
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldPouring(Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack container, CallbackInfoReturnable<Boolean> cir) {
        BucketItem self = (BucketItem) (Object) this;
        if (container != null && Buckets1165.poursItself(self)) cir.setReturnValue(self.emptyContents(player, level, pos, hit));
    }

    /** The place beside a block that takes no fluid: the same method again. */
    @WrapOperation(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BucketItem;emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean legacyconnector$oldPouringBeside(BucketItem self, Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack container,
            Operation<Boolean> original) {
        return Buckets1165.poursItself(self) ? self.emptyContents(player, level, pos, hit) : original.call(self, player, level, pos, hit, container);
    }
}
