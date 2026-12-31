package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.TRACKED}): the head of 1.7.10's {@code EntityTracker.addEntityToTracker(entity)}.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(ChunkMap.class)
public abstract class EntityTrackedHook1710Mixin {
    @Inject(method = "addEntity", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodTracked(Entity entity, CallbackInfo ci) {
        CoremodSitesEdits.tracked(entity);
    }
}
