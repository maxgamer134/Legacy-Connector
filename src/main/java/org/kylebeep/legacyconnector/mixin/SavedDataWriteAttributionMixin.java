package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Saved data whose file fails to write is named, and fails alone. NeoForge writes it on the I/O pool in one chain of tasks: a runtime exception (a null key
 * in the tag a mod built: {@code DataOutputStream.writeUTF(null)}) failed the chain, so no saved data queued after it was written for the rest of the
 * run, and the server's stop ended in that exception instead of a saved world. The old file stays, as the game writes beside it and renames.
 */
@Mixin(SavedData.class)
public abstract class SavedDataWriteAttributionMixin {
    private static final Logger LEGACYCONNECTOR$LOG = LoggerFactory.getLogger("LegacyConnector/SavedData");

    @ModifyArg(method = "save(Ljava/io/File;Lnet/minecraft/core/HolderLookup$Provider;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/IOUtilities;withIOWorker(Ljava/lang/Runnable;)V"))
    private Runnable legacyconnector$nameTheFailingData(Runnable write) {
        String owner = getClass().getName();
        return () -> {
            try {
                write.run();
            } catch (RuntimeException e) {
                LEGACYCONNECTOR$LOG.error("Saved data {} could not be written; the other saved data is", owner, e);
            }
        };
    }
}
