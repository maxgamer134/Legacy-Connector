package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbility;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122.FOOD_VALUES/FOOD_EATEN, MODEL_PART_SHOWN, SWEEPS}): 1.12.2 coremods answered the values of a food
 * a player eats and heard what it added ({@code FoodStats.addStats(ItemFood, ItemStack)}; 1.21: {@code Player.eat}), answered whether a player shows a skin
 * layer ({@code EntityPlayer.isWearing}; 1.21: {@code isModelPartShown}) and made a held item sweep like a sword ({@code attackTargetEntityWithCurrentItem};
 * 1.21: the sweep check of {@code Player.attack}). A no-op without such hooks.
 */
@CoremodHook
@Mixin(Player.class)
public abstract class PlayerGame1122Mixin {
    @WrapOperation(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"), require = 0)
    private void legacyconnector$coremodFoodEaten(FoodData data, FoodProperties food, Operation<Void> original, @Local(argsOnly = true) ItemStack stack) {
        if (!CoremodSitesGame1122.foodListed()) {
            original.call(data, food);
            return;
        }
        CoremodSitesGame1122.playerAte((Player) (Object) this, stack, data, food, () -> original.call(data, food));
    }

    @Inject(method = "isModelPartShown", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodModelPartShown(PlayerModelPart part, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesGame1122.MODEL_PART_SHOWN.listed()) return;
        Boolean shown = CoremodSitesGame1122.modelPartShown((Player) (Object) this, part);
        if (shown != null) cir.setReturnValue(shown);
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canPerformAction(Lnet/neoforged/neoforge/common/ItemAbility;)Z"), require = 0)
    private boolean legacyconnector$coremodSweeps(ItemStack stack, ItemAbility ability, Operation<Boolean> original) {
        boolean value = original.call(stack, ability);
        if (value || !CoremodSitesGame1122.SWEEPS.listed()) return value;
        return CoremodSitesGame1122.sweeps((Player) (Object) this, stack);
    }

    @WrapOperation(method = "updatePlayerPose", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isFallFlying()Z"), require = 0)
    private boolean legacyconnector$coremodFlightPose(Player player, Operation<Boolean> original) {
        boolean flying = original.call(player);
        return CoremodSitesGame1122.FLIGHT_CHECK.listed() ? CoremodSitesGame1122.flying(player, flying) : flying;
    }
}
