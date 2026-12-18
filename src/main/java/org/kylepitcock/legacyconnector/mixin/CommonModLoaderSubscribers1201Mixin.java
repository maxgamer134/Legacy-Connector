package org.kylepitcock.legacyconnector.mixin;

import net.neoforged.neoforge.internal.CommonModLoader;
import org.kylepitcock.legacyconnector.v1_20_1.AutoSubscribers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before mods are constructed (in parallel), the {@code @EventBusSubscriber} entries of translated mods' files are taken out of their scan data in one
 * single-threaded step; doing it in each mod's constructor raced with other constructors reading the scan data.
 */
@Mixin(CommonModLoader.class)
public abstract class CommonModLoaderSubscribers1201Mixin {
    @Inject(method = "begin", at = @At("HEAD"), require = 0)
    private static void legacyconnector$takeSubscribersFirst(Runnable periodicTask, boolean datagen, CallbackInfo ci) {
        AutoSubscribers1201.takeAllBeforeConstruction();
    }
}
