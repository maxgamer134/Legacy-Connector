package org.kylebeep.legacyconnector.mixin.embeddium;

import org.kylebeep.legacyconnector.client.SecondWorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumSectionDirtyMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.EmbeddiumWorldRenderer", remap = false)
public abstract class EmbeddiumSectionDirtyMixin {
    @Inject(method = "scheduleRebuildForChunk(IIIZ)V", at = @At("TAIL"), remap = false, require = 0)
    private void legacyconnector$sectionDirty(int x, int y, int z, boolean important, CallbackInfo ci) {
        SecondWorldView.sectionDirty(x, y, z, important, true);
    }
}
