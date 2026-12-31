package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.adapter.OwnWear1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A hosted 1.12.2 item that keeps its damage itself breaks by the damage it has after the hit ({@link OwnWear1122}). NeoForge's {@code damageItem} is no place
 * for it: it is asked before unbreaking, creative players and the setting of the damage. One whose maximum only the stack has can be damaged without a
 * {@code max_damage} component, and a hit of any size is asked of the enchantments in a time that ends. Every other stack is untouched.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackOwnWear1122Mixin {
    @ModifyReturnValue(method = "isDamageableItem", at = @At("RETURN"))
    private boolean legacyconnector$damageableByItsStack(boolean damageable) {
        return damageable || OwnWear1122.damageable((ItemStack) (Object) this);
    }

    @WrapOperation(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int legacyconnector$wholeHit(ServerLevel level, ItemStack stack, int amount, Operation<Integer> enchantments) {
        return OwnWear1122.left(stack, amount, points -> enchantments.call(level, stack, points));
    }

    @ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            index = 5, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;setDamageValue(I)V", shift = At.Shift.AFTER))
    private int legacyconnector$damageAfterTheHit(int reached) {
        return OwnWear1122.reached((ItemStack) (Object) this, reached);
    }
}
