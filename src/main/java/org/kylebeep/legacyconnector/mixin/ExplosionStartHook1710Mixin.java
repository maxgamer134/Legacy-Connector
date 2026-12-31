package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.EXPLOSION}): the head of 1.7.10's {@code Explosion.doExplosionA}, where a coremod changes the explosion.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(Explosion.class)
public abstract class ExplosionStartHook1710Mixin {
    @Shadow
    @Final
    private Level level;
    @Shadow
    @Final
    @Mutable
    private float radius;
    @Shadow
    @Final
    @Mutable
    private double x;
    @Shadow
    @Final
    @Mutable
    private double y;
    @Shadow
    @Final
    @Mutable
    private double z;
    @Shadow
    @Final
    @Mutable
    private boolean fire;
    @Shadow
    @Final
    @Mutable
    private Explosion.BlockInteraction blockInteraction;

    @Inject(method = "explode", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodExplode(CallbackInfo ci) {
        boolean breaks = blockInteraction != Explosion.BlockInteraction.KEEP;
        CoremodSitesEdits.Blast left = CoremodSitesEdits.explosion((Explosion) (Object) this, level, fire, breaks);
        if (left == null) return;
        radius = left.size();
        x = left.x();
        y = left.y();
        z = left.z();
        fire = left.fire();
        if (left.breaks() != breaks) blockInteraction = left.breaks() ? Explosion.BlockInteraction.DESTROY_WITH_DECAY : Explosion.BlockInteraction.KEEP;
        if (left.cancelled()) ci.cancel();
    }
}
