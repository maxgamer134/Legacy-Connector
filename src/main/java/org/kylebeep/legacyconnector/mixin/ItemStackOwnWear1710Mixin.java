package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.adapter.OwnWear1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The game's wear of a hosted 1.7.10 item that keeps its damage itself, or whose maximum only its stacks know, goes through the item ({@link OwnWear1710}).
 * What comes before stays the game's: NeoForge's hook, creative players, Unbreaking, the advancement. Every other stack is untouched.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackOwnWear1710Mixin {
    private static final String LEGACYCONNECTOR$HURT =
            "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V";

    @ModifyExpressionValue(method = LEGACYCONNECTOR$HURT, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z"))
    private boolean legacyconnector$wears(boolean damageable) {
        return damageable || OwnWear1710.view((ItemStack) (Object) this) != null;
    }

    @ModifyExpressionValue(method = LEGACYCONNECTOR$HURT, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getDamageValue()I"))
    private int legacyconnector$damageBefore(int stored) {
        return OwnWear1710.damage((ItemStack) (Object) this, stored);
    }

    @WrapOperation(method = LEGACYCONNECTOR$HURT, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int legacyconnector$wholeHit(ServerLevel level, ItemStack stack, int amount, Operation<Integer> enchantments) {
        return OwnWear1710.left(stack, amount, points -> enchantments.call(level, stack, points));
    }

    /** The new damage, worked out: the item is worn here, and what the game compares with the maximum says whether it broke. */
    @ModifyVariable(method = LEGACYCONNECTOR$HURT, index = 5, at = @At("STORE"))
    private int legacyconnector$wear(int sum, int amount) {
        return OwnWear1710.wear((ItemStack) (Object) this, sum, amount);
    }

    @WrapWithCondition(method = LEGACYCONNECTOR$HURT, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;setDamageValue(I)V"))
    private boolean legacyconnector$store(ItemStack stack, int damage) {
        return OwnWear1710.stores(stack, damage);
    }
}
