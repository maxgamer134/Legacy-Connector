package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.function.Supplier;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.compat.fabric.RecipeViewerPlugins;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PACK COMPAT (REI): the plugins of translated Fabric mods ({@link RecipeViewerPlugins}). */
@Pseudo
@Mixin(targets = "me.shedaniel.rei.forge.PluginDetectorImpl", remap = false)
public abstract class ReiFabricPluginsMixin {
    @Inject(method = "detectServerPlugins", at = @At("TAIL"), remap = false, require = 0)
    private void legacyconnector$fabricServerPlugins(CallbackInfo ci) {
        RecipeViewerPlugins.rei("Server", FMLEnvironment.getDist().isClient());
    }

    @Inject(method = "detectCommonPlugins", at = @At("TAIL"), remap = false, require = 0)
    private void legacyconnector$fabricCommonPlugins(CallbackInfo ci) {
        RecipeViewerPlugins.rei("", FMLEnvironment.getDist().isClient());
    }

    @ModifyReturnValue(method = "detectClientPlugins", at = @At("RETURN"), remap = false, require = 0)
    private Supplier<Runnable> legacyconnector$fabricClientPlugins(Supplier<Runnable> detect) {
        return () -> legacyconnector$then(detect.get());
    }

    @Unique
    private static Runnable legacyconnector$then(Runnable detect) {
        return () -> {
            detect.run();
            RecipeViewerPlugins.rei("Client", true);
        };
    }
}
