package org.kylebeep.legacyconnector.mixin;

import java.util.function.Supplier;
import net.minecraft.util.profiling.ActiveProfiler;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122.PROFILER_START/PROFILER_END/PROFILER_END_START}): 1.12.2 coremods heard the profiler's sections
 * start and end ({@code Profiler.startSection/endSection/endStartSection}, first thing). The running 1.21 profiler: its {@code popPush} pops and pushes
 * through the other two (as 1.12's endStartSection did), and the name-supplier variants push through {@code push(String)}, so those only hear the switch.
 * Server and client threads only. A no-op without such hooks.
 */
@CoremodHook
@Mixin(ActiveProfiler.class)
public abstract class ActiveProfilerGame1122Mixin {
    @Inject(method = "push(Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPush(String name, CallbackInfo ci) {
        if (CoremodSitesGame1122.profilerListed()) CoremodSitesGame1122.profilerStart(name);
    }

    @Inject(method = "pop()V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPop(CallbackInfo ci) {
        if (CoremodSitesGame1122.profilerListed()) CoremodSitesGame1122.profilerEnd();
    }

    @Inject(method = "popPush(Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPopPush(String name, CallbackInfo ci) {
        if (CoremodSitesGame1122.PROFILER_END_START.listed()) CoremodSitesGame1122.profilerEndStart(name);
    }

    @Inject(method = "popPush(Ljava/util/function/Supplier;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPopPushSupplied(Supplier<String> name, CallbackInfo ci) {
        if (CoremodSitesGame1122.PROFILER_END_START.listed() && name != null && CoremodSitesGame1122.profilerWantsName(true)) {
            CoremodSitesGame1122.profilerEndStart(name.get());
        }
    }

    @Inject(method = "popPush(Ljava/lang/String;)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodProfilerSwitched(String name, CallbackInfo ci) {
        if (CoremodSitesGame1122.PROFILER_SWITCHED.listed()) CoremodSitesGame1122.profilerSwitched(name);
    }

    @Inject(method = "popPush(Ljava/util/function/Supplier;)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodProfilerSwitchedSupplied(Supplier<String> name, CallbackInfo ci) {
        if (CoremodSitesGame1122.PROFILER_SWITCHED.listed() && name != null && CoremodSitesGame1122.profilerWantsName(true)) {
            CoremodSitesGame1122.profilerSwitched(name.get());
        }
    }
}
