package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSites.HEAL_RATE}, {@code CoremodSitesFood.STARVATION_RATE}): 1.7.10 coremods that changed the 80 ticks
 * between natural heals, or between two starvation hits, are called here.
 * Without the hook list: MOD-SPECIFIC COMPAT (Fisk's Superheroes): its coremod asked {@code ASMHooks.getHealRate} for the number of ticks between natural
 * heals (healing factors heal faster, some powers not at all). See {@code compat.fiskheroes.FiskHeroesHooks}; a no-op without the mod.
 * <p>Priority 1100: a legacy mod overwrites {@code tick} (priority 1000), and Mixin refuses an injector of the same priority into it, which stops the game.
 */
@Mixin(value = FoodData.class, priority = 1100)
public abstract class FoodDataHealRateMixin {
    @Unique
    private Player legacyconnector$player;

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void legacyconnector$rememberPlayer(Player player, CallbackInfo ci) {
        legacyconnector$player = player;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=80", ordinal = 0), require = 0)
    private int legacyconnector$slowHealRate(int rate) {
        return legacyconnector$player == null ? rate : legacyconnector$rate(rate);
    }

    /** The second 80, between two starvation hits: its own place (a coremod that patched both 80s has one hook at each). */
    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=80", ordinal = 1), require = 0)
    private int legacyconnector$starveRate(int rate) {
        if (legacyconnector$player == null) return rate;
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood.STARVATION_RATE.listed()
                ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood.starvationRate(legacyconnector$player, rate)
                : rate;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=10"), require = 0)
    private int legacyconnector$fastHealRate(int rate) {
        if (legacyconnector$player == null) return rate;
        // the saturated heal runs 8 times as often as the 80-tick one
        int scaled = legacyconnector$rate(80);
        return scaled == 80 ? rate : (scaled == Integer.MAX_VALUE ? scaled : Math.max(1, scaled / 8));
    }

    /** The exhaustion of the game's two natural heals ({@code CoremodSitesFood.HEAL_COST}): a coremod that heals faster made each heal cost less. */
    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;addExhaustion(F)V"), require = 0)
    private float legacyconnector$healCost(float exhaustion) {
        return legacyconnector$player == null || !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood.HEAL_COST.listed() ? exhaustion
                : org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesFood.healCost(legacyconnector$player, exhaustion);
    }

    @Unique
    private int legacyconnector$rate(int rate) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.HEAL_RATE.listed() ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.healRate(legacyconnector$player, rate)
                : org.kylebeep.legacyconnector.v1_7_10.compat.fiskheroes.FiskHeroesHooks.healRate(legacyconnector$player, rate);
    }
}
