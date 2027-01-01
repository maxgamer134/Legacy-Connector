package org.kylebeep.legacyconnector.mixinplugin.late.stages.mixins;

import org.kylebeep.legacyconnector.mixinplugin.late.stages.Stages;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.20.1 mod's hook on {@code ChunkStatus.generate}, as the loader hands it over. */
@Mixin(ChunkStatus.class)
public abstract class OldModStageMixin {
    @Inject(method = "generate", at = @At("HEAD"))
    private void oldmod$generate(CallbackInfoReturnable<?> cir) {
        Stages.asked();
    }
}
