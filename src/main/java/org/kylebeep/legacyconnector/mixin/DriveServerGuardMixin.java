package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.spongepowered.asm.mixin.Mixin;

/** In a test run's drive only: what a mod's tick listener (or anything else of a tick) throws is reported and the server goes on. In a game: nothing. */
@Mixin(MinecraftServer.class)
public abstract class DriveServerGuardMixin {
    @WrapMethod(method = "tickChildren")
    private void legacyconnector$driveGoesOn(BooleanSupplier hasTime, Operation<Void> original) {
        try {
            original.call(hasTime);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            Drive.crashed("-", "server", "tick", t);
        }
    }
}
