package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site {@code CoremodSitesWhole1122.WORLD_TICK}: the end of {@code WorldServer.tick}. A no-op without such a hook. */
@CoremodHook
@Mixin(ServerLevel.class)
public abstract class ServerLevelTickHook1122Mixin {
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodTicked(CallbackInfo ci) {
        if (CoremodSitesWhole1122.WORLD_TICK.listed()) CoremodSitesWhole1122.ticked((ServerLevel) (Object) this);
    }
}
