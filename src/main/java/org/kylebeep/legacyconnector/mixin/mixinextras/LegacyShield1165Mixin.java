package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbility;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36's {@code Item.isShield(stack, entity)}: 1.21.1 asks the stack for the {@code SHIELD_BLOCK} ability when an entity blocks and when a player's
 * shield takes the blocked damage. For a 1.16 item that overrides {@code isShield} (marked {@link Hooks1165.Shield}) blocking follows the use animation and
 * the damage asks {@code isShield} with the entity holding it, as in 1.16; every other stack keeps NeoForge's answer.
 */
@Mixin(Player.class)
public abstract class LegacyShield1165Mixin {
    @WrapOperation(method = "hurtCurrentlyUsedShield", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canPerformAction(Lnet/neoforged/neoforge/common/ItemAbility;)Z"), require = 0)
    private boolean legacyconnector$legacyShield(ItemStack stack, ItemAbility ability, Operation<Boolean> original) {
        Boolean own = Hooks1165.shieldAbility(stack, ability, (LivingEntity) (Object) this);
        return own != null ? own : original.call(stack, ability);
    }
}
