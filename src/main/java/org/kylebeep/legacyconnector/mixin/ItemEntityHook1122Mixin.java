package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.ITEM_GRAVITY_APPLIED}, {@code ITEM_ENTITY_HURT}): 1.12.2 coremods apply an item entity's gravity themselves in place of {@code motionY -= 0.04}, and end the damage to item entities first thing. A no-op without such a hook.
 */
@CoremodHook
@Mixin(ItemEntity.class)
public abstract class ItemEntityHook1122Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;applyGravity()V"), require = 0)
    private void legacyconnector$coremodItemGravityApplied(ItemEntity self, Operation<Void> original) {
        if (CoremodSitesMore1122.ITEM_GRAVITY_APPLIED.listed() && CoremodSitesMore1122.itemGravityApplied(self)) return;
        original.call(self);
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodItemEntityHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesMore1122.ITEM_ENTITY_HURT.listed()) return;
        Boolean answer = CoremodSitesMore1122.itemEntityHurt((ItemEntity) (Object) this, source, amount);
        if (answer != null) cir.setReturnValue(answer);
    }
}
