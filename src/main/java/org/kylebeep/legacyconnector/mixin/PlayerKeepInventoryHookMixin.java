package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.KEEP_INVENTORY}): 1.7.10 coremods replaced the keepInventory rule check of
 * {@code EntityPlayerMP.onDeath} (abilities that keep a player's items). Read where the dying player drops the inventory and the experience;
 * {@link ServerPlayerKeepInventoryHookMixin} carries it to the respawned player. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Player.class)
public abstract class PlayerKeepInventoryHookMixin {
    @WrapOperation(method = "dropEquipment", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"),
            require = 0)
    private boolean legacyconnector$coremodKeepInventory(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original) {
        boolean rule = original.call(rules, key);
        if (rule || key != GameRules.RULE_KEEPINVENTORY || !CoremodSitesWorld.KEEP_INVENTORY.listed()) return rule;
        return CoremodSitesWorld.keepsInventoryOnDeath((Player) (Object) this);
    }

    @WrapOperation(method = "getBaseExperienceReward", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"), require = 0)
    private boolean legacyconnector$coremodKeepExperience(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original) {
        boolean rule = original.call(rules, key);
        if (rule || key != GameRules.RULE_KEEPINVENTORY || !CoremodSitesWorld.KEEP_INVENTORY.listed()) return rule;
        return CoremodSitesWorld.keptAtDeath((Player) (Object) this);
    }
}
