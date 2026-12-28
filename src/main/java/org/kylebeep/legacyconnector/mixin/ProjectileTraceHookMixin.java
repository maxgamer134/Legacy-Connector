package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodProjectiles;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.PROJECTILE_TRACE}): 1.7.10 coremods changed the block a fireball's or thrown entity's move
 * hits. No-op without such hooks; other projectiles are untouched.
 */
@CoremodHook
@Mixin(ProjectileUtil.class)
public abstract class ProjectileTraceHookMixin {
    @WrapOperation(method = "getHitResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"), require = 0)
    private static BlockHitResult legacyconnector$coremodTrace(Level level, ClipContext context, Operation<BlockHitResult> original, Vec3 pos, Entity projectile) {
        BlockHitResult hit = original.call(level, context);
        if (!CoremodSitesWorld.PROJECTILE_TRACE.listed() || !(projectile instanceof ThrowableProjectile || projectile instanceof AbstractHurtingProjectile)) return hit;
        return CoremodProjectiles.trace(projectile, context.getFrom(), context.getTo(), hit, false);
    }
}
