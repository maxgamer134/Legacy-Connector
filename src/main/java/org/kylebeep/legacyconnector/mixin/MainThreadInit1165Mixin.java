package org.kylebeep.legacyconnector.mixin;

import net.neoforged.neoforge.internal.CommonModLoader;
import org.kylebeep.legacyconnector.v1_20_1.MainThreadInit1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The main thread initialises the main classes of mods for 1.13.2 to 1.16.5 while it waits for the loading workers, as Forge did ({@link MainThreadInit1165}). */
@Mixin(CommonModLoader.class)
public abstract class MainThreadInit1165Mixin {
    @ModifyVariable(method = "begin", at = @At("HEAD"), argsOnly = true, require = 0)
    private static Runnable legacyconnector$initialiseModClasses(Runnable periodicTask) {
        return MainThreadInit1165.duringLoading(periodicTask);
    }
}
