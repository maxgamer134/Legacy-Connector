package org.kylebeep.legacyconnector.mixin;

import net.neoforged.neoforge.common.IOUtilities;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The saved data of a world is written by a chain of tasks in which each waits for the one before: after one that throws, none runs any more, and nothing is
 * saved for the rest of the session. The task that clears temporary files throws when a file of the data folder goes away while it lists them, and old mods
 * write and delete files of their own there.
 */
@Mixin(IOUtilities.class)
public class IOUtilitiesGuardMixin {
    @ModifyVariable(method = "withIOWorker", at = @At("HEAD"), argsOnly = true, require = 0)
    private static Runnable legacyconnector$contained(Runnable task) {
        return SavedDataFiles.contained(task);
    }
}
