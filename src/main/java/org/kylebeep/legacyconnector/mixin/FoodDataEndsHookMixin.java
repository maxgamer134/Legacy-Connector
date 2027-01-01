package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesHeads.FOOD_BEFORE} and {@code FOOD_AFTER}): 1.7.10 and 1.12.2 coremods put a hook at the head or the end of
 * {@code FoodStats.addStats(food, saturation modifier)}, through which every food went; here those are both forms of {@code eat}. No-ops without such hooks.
 */
@CoremodHook
@Mixin(FoodData.class)
public abstract class FoodDataEndsHookMixin {
    @Inject(method = "eat(IF)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBeforeFood(int food, float modifier, CallbackInfo ci) {
        if (CoremodSitesHeads.FOOD_BEFORE.listed() && CoremodSitesHeads.foodRefused(this, food, modifier)) ci.cancel();
    }

    @Inject(method = "eat(IF)V", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodAfterFood(int food, float modifier, CallbackInfo ci) {
        if (CoremodSitesHeads.FOOD_AFTER.listed()) CoremodSitesHeads.foodAdded(this, food, modifier);
    }

    @Inject(method = "eat(Lnet/minecraft/world/food/FoodProperties;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBeforeFoodProperties(FoodProperties food, CallbackInfo ci) {
        if (CoremodSitesHeads.FOOD_BEFORE.listed()
                && CoremodSitesHeads.foodRefused(this, food.nutrition(), CoremodSitesFood.modifier(food.nutrition(), food.saturation()))) ci.cancel();
    }

    @Inject(method = "eat(Lnet/minecraft/world/food/FoodProperties;)V", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodAfterFoodProperties(FoodProperties food, CallbackInfo ci) {
        if (CoremodSitesHeads.FOOD_AFTER.listed())
            CoremodSitesHeads.foodAdded(this, food.nutrition(), CoremodSitesFood.modifier(food.nutrition(), food.saturation()));
    }
}
