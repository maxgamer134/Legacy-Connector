package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;

/**
 * Coremod hook site (generic, {@code CoremodSites.ARROW_TARGET}): 1.7.10 coremods changed which entities the server treats as arrows when a player attacks
 * (arrows are not attackable). A hook can only take an entity out of that class here (the game's check then goes on to cast it). A no-op without such a hook.
 */
@CoremodHook
@Mixin(targets = "net.minecraft.server.network.ServerGamePacketListenerImpl$1")
public abstract class AttackArrowCheckHookMixin {
    @Final
    @Shadow(aliases = "val$entity", remap = false)
    private Entity val$entity;

    // The instanceof itself is wrapped: @ModifyExpressionValue types this target Class, so a boolean handler failed at class load. Not an @Expression:
    // MixinExtras 0.4.1 (NeoForge 21.1.172 and older) does not know them. The first of two: the second is the cast behind it, which cannot be wrapped.
    @WrapOperation(method = "onAttack", constant = @Constant(classValue = AbstractArrow.class, ordinal = 0), require = 0)
    private boolean legacyconnector$coremodAttackArrow(Object target, Operation<Boolean> original) {
        return original.call(target) && !(CoremodSites.ARROW_TARGET.listed() && !CoremodSites.isArrowTarget(val$entity));
    }
}
