package org.kylebeep.legacyconnector.mixin;

import java.util.function.Supplier;
import net.minecraft.util.profiling.InactiveProfiler;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122.PROFILER_START/PROFILER_END/PROFILER_END_START}): 1.12.2 coremods heard the profiler's sections
 * start and end ({@code Profiler.startSection/endSection/endStartSection}). 1.12 called those hooks whether profiling was on or not; the 1.21 game profiles
 * through this empty profiler while profiling is off, so its methods are the places then. {@code popPush} hears the switch, the end and the start, as
 * 1.12's endStartSection did. Server and client threads only. A no-op without such hooks.
 */
@CoremodHook
@Mixin(InactiveProfiler.class)
public abstract class InactiveProfilerGame1122Mixin {
    @Inject(method = "push(Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPush(String name, CallbackInfo ci) {
        if (CoremodSitesGame1122.profilerListed()) CoremodSitesGame1122.profilerStart(name);
    }

    @Inject(method = "push(Ljava/util/function/Supplier;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPushSupplied(Supplier<String> name, CallbackInfo ci) {
        if (CoremodSitesGame1122.PROFILER_START.listed() && name != null && CoremodSitesGame1122.profilerWantsName(false)) {
            CoremodSitesGame1122.profilerStart(name.get());
        }
    }

    @Inject(method = "pop()V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPop(CallbackInfo ci) {
        if (CoremodSitesGame1122.profilerListed()) CoremodSitesGame1122.profilerEnd();
    }

    @Inject(method = "popPush(Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPopPush(String name, CallbackInfo ci) {
        if (!CoremodSitesGame1122.profilerListed()) return;
        CoremodSitesGame1122.profilerEndStart(name);
        CoremodSitesGame1122.profilerEnd();
        CoremodSitesGame1122.profilerStart(name);
        CoremodSitesGame1122.profilerSwitched(name);
    }

    @Inject(method = "popPush(Ljava/util/function/Supplier;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodProfilerPopPushSupplied(Supplier<String> name, CallbackInfo ci) {
        if (!CoremodSitesGame1122.profilerListed()) return;
        String n = name != null && CoremodSitesGame1122.profilerWantsName(true) ? name.get() : null;
        if (n != null) CoremodSitesGame1122.profilerEndStart(n);
        CoremodSitesGame1122.profilerEnd();
        if (n != null) CoremodSitesGame1122.profilerStart(n);
        if (n != null) CoremodSitesGame1122.profilerSwitched(n);
    }
}
