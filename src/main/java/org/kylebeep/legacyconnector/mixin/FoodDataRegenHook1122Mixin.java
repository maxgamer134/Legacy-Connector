package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.injection.At;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.NATURAL_REGENERATION}): 1.12.2 coremods answer the naturalRegeneration rule for a player in {@code FoodStats.onUpdate}. A no-op without such a hook.
 * <p>Priority 1100: a legacy mod overwrites {@code tick} (priority 1000), and Mixin refuses an injector of the same priority into it, which stops the game.
 */
@CoremodHook
@Mixin(value = FoodData.class, priority = 1100)
public abstract class FoodDataRegenHook1122Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"), require = 0)
    private boolean legacyconnector$coremodNaturalRegeneration(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original,
            @Local(argsOnly = true) Player player) {
        boolean value = original.call(rules, key);
        return CoremodSitesMore1122.NATURAL_REGENERATION.listed() && key == GameRules.NATURAL_HEALTH_REGENERATION ? CoremodSitesMore1122.naturalRegeneration(player, value) : value;
    }
}
