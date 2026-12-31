package org.kylebeep.legacyconnector.mixinplugin.late.stages.mixins;

import org.kylebeep.legacyconnector.mixinplugin.late.stages.Stages;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.20.1 mod's hooks on the stages themselves, which were lambdas of {@code ChunkStatus}. */
@Mixin(ChunkStatus.class)
public abstract class OldModLambdaMixin {
    @Inject(method = {"lambda$static$4", "lambda$static$11"}, at = @At("HEAD"))
    private static void oldmod$stage(CallbackInfo ci) {
        Stages.hooked();
    }

    @Inject(method = "lambda$static$12", at = @At("HEAD"))
    private static void oldmod$light(CallbackInfoReturnable<?> cir) {
        Stages.hooked();
    }
}
