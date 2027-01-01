package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122b.HAND_ATTACK_STRENGTH}): 1.12.2 coremods hooked {@code ItemRenderer.updateEquippedItem}, the
 * attack strength the first person hand's height follows. 1.21's {@code ItemInHandRenderer.tick} reads it the same way. A no-op without such a hook.
 */
@CoremodHook
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererHookRender1122bMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackStrengthScale(F)F"), require = 0)
    private float legacyconnector$coremodHandAttackStrength(LocalPlayer player, float partialTick, Operation<Float> original) {
        float value = original.call(player, partialTick);
        return CoremodSitesRender1122b.HAND_ATTACK_STRENGTH.listed() ? CoremodSitesRender1122b.floatValue(CoremodSitesRender1122b.HAND_ATTACK_STRENGTH, value) : value;
    }

    @org.spongepowered.asm.mixin.Shadow
    private net.minecraft.world.item.ItemStack mainHandItem;

    /** Coremod hook site (generic, {@code CoremodSitesR8A1122.EMPTY_HAND}): the empty hand test, the second read of "is the main hand". */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderArmWithItem", at = @At(value = "LOAD", ordinal = 1), ordinal = 0, require = 0)
    private boolean legacyconnector$coremodEmptyHand(boolean mainHand) {
        return org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.EMPTY_HAND.listed()
                ? org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.emptyHandDrawn(mainHand, mainHandItem) : mainHand;
    }

    /** Coremod hook site (generic, {@code CoremodSitesR8A1122.REEQUIP}): whether a hand goes down, asked for the main hand and for the off hand. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/ClientHooks;shouldCauseReequipAnimation("
            + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;I)Z"), require = 0)
    private boolean legacyconnector$coremodReequip(net.minecraft.world.item.ItemStack shown, net.minecraft.world.item.ItemStack held, int slot, Operation<Boolean> original) {
        Boolean said = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.REEQUIP.listed()
                ? org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.reequip(shown, held, slot) : null;
        return said != null ? said : original.call(shown, held, slot);
    }
}
