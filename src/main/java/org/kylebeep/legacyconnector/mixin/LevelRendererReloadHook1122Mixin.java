package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesChunk1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesChunk1122.CHUNKS_RELOADED}): 1.12.2 coremods forget what they kept of the chunks when {@code RenderGlobal
 * .loadRenderers} starts them anew; {@code LevelRenderer.allChanged} is that method, with Sodium too. A no-op without such a hook.
 */
@CoremodHook
@Mixin(LevelRenderer.class)
public abstract class LevelRendererReloadHook1122Mixin {
    @Shadow
    private ClientLevel level;

    @Inject(method = "allChanged()V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodChunksReloaded(CallbackInfo ci) {
        if (level != null) CoremodSitesChunk1122.reloaded();
    }
}
