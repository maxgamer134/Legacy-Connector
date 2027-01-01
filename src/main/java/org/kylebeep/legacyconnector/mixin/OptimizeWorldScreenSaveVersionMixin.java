package org.kylebeep.legacyconnector.mixin;

import com.mojang.datafixers.DataFixer;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.kylebeep.legacyconnector.client.WorldQuestionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * "Optimize World" writes {@code level.dat} and all chunks of a world without opening it. One a newer build of the layer saved is asked about first, as when it
 * is opened, and a change of the layer's data that was cut short is finished before ({@code SaveVersion.optimizing}).
 */
@Mixin(OptimizeWorldScreen.class)
public abstract class OptimizeWorldScreenSaveVersionMixin {
    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$ask(Minecraft minecraft, BooleanConsumer callback, DataFixer dataFixer, LevelStorageSource.LevelStorageAccess levelStorage, boolean eraseCache,
            CallbackInfoReturnable<OptimizeWorldScreen> cir) {
        if (!WorldQuestionScreen.mayOptimize(levelStorage, () -> minecraft.setScreen(OptimizeWorldScreen.create(minecraft, callback, dataFixer, levelStorage, eraseCache)),
                () -> callback.accept(false))) cir.setReturnValue(null);
    }
}
