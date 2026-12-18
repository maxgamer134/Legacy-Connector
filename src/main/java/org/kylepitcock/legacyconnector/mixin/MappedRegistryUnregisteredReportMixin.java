package org.kylepitcock.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla's freeze fails with "Some intrusive holders were not registered: [Reference{null=[unregistered]}]", naming neither the registry nor the object.
 * A block, item or entity type a mod built and never registered (a 1.20.1 mod's static field outside its deferred register, an entry of a skipped
 * register) is named here first, with its class, so the report says which mod it is. Objects of a side-by-side library copy's relocated classes are
 * dropped (see the inject), and so are those of a hosted mod whose loading failed and was contained (its register handler stopped before it registered
 * what it had built; the mod is quarantined), and so are those of jars written before 1.18.2 (1.7.10, 1.12.2, 1.16.5...): those versions had no
 * intrusive holders, so a mod could build blocks it never registered (ones its config turned off, a 1.7.10 mod's block made for a recipe at world start,
 * which made the freeze on leaving a world fail); a translated 1.20.1 mod's other objects are put on that
 * mod ({@code LoadGuard1201.containUnregistered}); everything else keeps vanilla's failure.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryUnregisteredReportMixin {
    @Shadow private Map<Object, Holder.Reference<Object>> unregisteredIntrusiveHolders;
    @Shadow @Final private ResourceKey<?> key;

    /** Who built each object of a built-in registry while mods load: a translated mod's object of a vanilla class (a plain item) is still put on it. */
    @Inject(method = "createIntrusiveHolder", at = @At("RETURN"), require = 0)
    private void legacyconnector$noteBuilder(Object value, CallbackInfoReturnable<?> ci) {
        org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.noteBuilt(value);
    }

    @Inject(method = "freeze", at = @At("HEAD"), require = 0)
    private void legacyconnector$nameUnregistered(CallbackInfoReturnable<?> ci) {
        Map<Object, Holder.Reference<Object>> pending = unregisteredIntrusiveHolders;
        if (pending == null || pending.isEmpty()) return;
        // objects a side-by-side library copy built for its own registration path, left out because the native build owns those ids: no one can reach them
        // through the registry, so they are dropped instead of failing the freeze
        java.util.List<String> dropped = new java.util.ArrayList<>();
        // the map is rebuilt, not trimmed in place: vanilla trusts its count (IntrusiveHolders)
        org.kylepitcock.legacyconnector.core.IntrusiveHolders.Result first = org.kylepitcock.legacyconnector.core.IntrusiveHolders.rebuildWithout(pending, value -> {
            if (value != null && preHolderVersion(value)) {
                if (dropped.size() < 20) dropped.add(value.getClass().getName() + " (" + org.kylepitcock.legacyconnector.util.LegacyCallers.builtBy(value) + " mod)");
                return true;
            }
            if (value != null && org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.ofFailedMod(value.getClass())) {
                if (dropped.size() < 20) dropped.add(value.getClass().getName() + " (of a mod whose loading failed)");
                return true;
            }
            if (value == null || !value.getClass().getName().startsWith("legacyconnector_relocated.")) return false;
            if (dropped.size() < 20) dropped.add(value.getClass().getName());
            return true;
        });
        if (first.countWasWrong())
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Registry {}: its unregistered-holder map counted {} but held {} on thread {}; rebuilt",
                    key.location(), first.reportedSize(), first.entries(), Thread.currentThread().getName());
        if (!dropped.isEmpty())
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").warn("Registry {}: {} object(s) a side-by-side library copy, a failed mod or a mod written before 1.18.2 built and never registered are dropped: {}",
                    key.location(), dropped.size(), dropped);
        // objects a failed supplier was building when a plain stand-in took its id (ForgeApi1201.standIn): the failure is already reported
        // and objects of mods that failed and were contained: their later registration never ran
        java.util.Set<String> failedMods = org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.failed().keySet();
        int orphans = org.kylepitcock.legacyconnector.core.IntrusiveHolders.rebuildWithout(pending, v -> org.kylepitcock.legacyconnector.v1_20_1.StandInOrphans1201.orphan(v)
                || org.kylepitcock.legacyconnector.v1_20_1.StandInOrphans1201.ofFailedMod(v, failedMods)).dropped();
        if (orphans > 0)
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn(
                    "Registry {}: {} object(s) of entries replaced by a stand-in or of mods that failed to load are dropped", key.location(), orphans);
        if (pending.isEmpty()) return;
        // objects of a translated 1.20.1 mod whose registration failed and was contained: put on that mod instead of failing every mod's start
        java.util.Set<Object> contained = org.kylepitcock.legacyconnector.v1_20_1.LoadGuard1201.containUnregistered(key.location().toString(), pending.keySet());
        if (!contained.isEmpty()) {
            org.kylepitcock.legacyconnector.core.IntrusiveHolders.rebuildWithout(pending, contained::contains);
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Registry {}: {} object(s) of translated mods built and never registered are left out",
                    key.location(), contained.size());
        }
        if (pending.isEmpty()) return;
        java.util.List<String> names = new java.util.ArrayList<>();
        for (Object value : pending.keySet()) {
            if (names.size() >= 20) break;
            names.add(value == null ? "null" : value.getClass().getName() + " (" + value + ", built by "
                    + org.kylepitcock.legacyconnector.v1_20_1.StandInOrphans1201.describe(value) + ")");
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").error("Registry {} freezes with {} object(s) built and never registered: {}", key.location(), pending.size(), names);
    }

    private static boolean preHolderVersion(Object value) {
        return org.kylepitcock.legacyconnector.util.LegacyCallers.beforeIntrusiveHolders(org.kylepitcock.legacyconnector.util.LegacyCallers.builtBy(value));
    }
}
