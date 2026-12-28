package org.kylebeep.legacyconnector.mixin;

import net.neoforged.neoforge.internal.CommonModLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks the moment every mod's client setup has run: {@code CommonModLoader.load} dispatches common setup, then sided setup, then its registration
 * task. Forge 36 to 40 posted {@code TextureStitchEvent.Pre} after client setup; the layer's legacy stitch waits for this mark on the first load
 * ({@code Client1182.lateStitch}).
 */
@Mixin(CommonModLoader.class)
public abstract class ClientSetupDone1182Mixin {
    @Inject(method = "load", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/ModLoader;runInitTask(Ljava/lang/String;Ljava/util/concurrent/Executor;Ljava/lang/Runnable;Ljava/lang/Runnable;)V"),
            require = 0)
    private static void legacyconnector$sidedSetupDone(java.util.concurrent.Executor syncExecutor, java.util.concurrent.Executor parallelExecutor, CallbackInfo ci) {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) org.kylebeep.legacyconnector.v1_18_2.client.Client1182.sidedSetupDone();
    }
}
