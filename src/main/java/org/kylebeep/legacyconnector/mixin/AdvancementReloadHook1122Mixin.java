package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.ServerAdvancementManager;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122b}): 1.12.2's AdvancementManager.reload, list built, is 1.21's apply end; its file reads and
 * the builders before the list is built are 1.21's apply start, over the files about to be parsed.
 */
@CoremodHook
@Mixin(ServerAdvancementManager.class)
public abstract class AdvancementReloadHook1122Mixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodAdvancementsAboutToLoad(java.util.Map<?, ?> json, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller profiler, CallbackInfo ci) {
        if (CoremodSitesGame1122b.ADVANCEMENT_FILE_READ.listed() || CoremodSitesGame1122b.ADVANCEMENTS_ABOUT_TO_BUILD.listed()) {
            CoremodSitesGame1122b.advancementsAboutToLoad(
                    (java.util.Map<net.minecraft.resources.Identifier, com.google.gson.JsonElement>) (java.util.Map<?, ?>) json);
        }
    }

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodAdvancementsBuilt(java.util.Map<?, ?> json, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller profiler, CallbackInfo ci) {
        if (CoremodSitesGame1122b.ADVANCEMENTS_BUILT.listed()) CoremodSitesGame1122b.advancementsBuilt(((ServerAdvancementManager) (Object) this).tree());
    }
}
