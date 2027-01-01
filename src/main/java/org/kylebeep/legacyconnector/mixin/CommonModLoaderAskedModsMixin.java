package org.kylebeep.legacyconnector.mixin;

import java.util.concurrent.Executor;
import net.neoforged.neoforge.internal.CommonModLoader;
import org.kylebeep.legacyconnector.core.AskedModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Mods ask FML's mod list for other mods from their constructors on, so the list gets its answers ({@link AskedModList}) before the first of them runs. */
@Mixin(CommonModLoader.class)
public abstract class CommonModLoaderAskedModsMixin {
    @ModifyArg(method = "begin", index = 1, require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/neoforged/fml/ModLoader;gatherAndInitializeMods(Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;Ljava/lang/Runnable;)V"))
    private static Executor legacyconnector$answersBeforeConstructors(Executor parallel) {
        return AskedModList.beforeConstructors(parallel);
    }
}
