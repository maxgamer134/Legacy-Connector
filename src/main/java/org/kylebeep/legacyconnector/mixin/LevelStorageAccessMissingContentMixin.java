package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.core.WorldQuestion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A dedicated server reads {@code level.dat} here, before it writes anything of the world: FML asked about missing blocks and items at this point and
 * stopped the server on a no. The client asks on a screen ({@code WorldOpenFlowsMissingContentMixin}).
 */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessMissingContentMixin {
    @Inject(method = "readAdditionalLevelSaveData", at = @At("TAIL"))
    private void legacyconnector$askServer(boolean fallback, CallbackInfo ci) {
        if (!FMLEnvironment.getDist().isDedicatedServer()) return;
        var world = (LevelStorageSource.LevelStorageAccess) (Object) this;
        if (WorldQuestion.askServer(world)) return;
        world.safeClose();
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").info("The world stays closed, stopping the server");
        System.exit(0);
    }
}
