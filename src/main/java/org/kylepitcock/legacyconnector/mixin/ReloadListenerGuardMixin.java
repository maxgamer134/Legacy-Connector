package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Resource reload listeners that translated mods or the layer register on the client's resource manager (directly, or through
 * {@code RegisterClientReloadListenersEvent}) are guarded: one that throws no longer fails the whole resource reload, after which Minecraft
 * drops every resource pack the player selected. See {@link org.kylepitcock.legacyconnector.core.event.GuardedReloadListeners}.
 */
@Mixin(ReloadableResourceManager.class)
public abstract class ReloadListenerGuardMixin {
    @ModifyVariable(method = "registerReloadListener", at = @At("HEAD"), argsOnly = true, require = 0)
    private PreparableReloadListener legacyconnector$guard(PreparableReloadListener listener) {
        return org.kylepitcock.legacyconnector.core.event.GuardedReloadListeners.guard(listener);
    }

    @ModifyVariable(method = "registerReloadListenerIfNotPresent", at = @At("HEAD"), argsOnly = true, require = 0)
    private PreparableReloadListener legacyconnector$guardIfNotPresent(PreparableReloadListener listener) {
        return org.kylepitcock.legacyconnector.core.event.GuardedReloadListeners.guard(listener);
    }
}
