package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.KEEP_INVENTORY}): the respawned player takes the inventory and experience over from the
 * dead one when a hook let that player keep them at death ({@link PlayerKeepInventoryHookMixin}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerKeepInventoryHookMixin {
    @WrapOperation(method = "restoreFrom", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"),
            require = 0)
    private boolean legacyconnector$coremodKeepInventory(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original,
            @Local(argsOnly = true) ServerPlayer that) {
        boolean rule = original.call(rules, key);
        if (rule || key != GameRules.RULE_KEEPINVENTORY || !CoremodSitesWorld.KEEP_INVENTORY.listed()) return rule;
        return CoremodSitesWorld.takeKept(that);
    }
}
