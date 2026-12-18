package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.ServerAdvancementManager;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site (generic, {@code CoremodSitesGame1122b.ADVANCEMENTS_BUILT}): 1.12.2's AdvancementManager.reload, list built, is 1.21's apply end. */
@CoremodHook
@Mixin(ServerAdvancementManager.class)
public abstract class AdvancementReloadHook1122Mixin {
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodAdvancementsBuilt(java.util.Map<?, ?> json, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller profiler, CallbackInfo ci) {
        if (CoremodSitesGame1122b.ADVANCEMENTS_BUILT.listed()) CoremodSitesGame1122b.advancementsBuilt(((ServerAdvancementManager) (Object) this).tree());
    }
}
