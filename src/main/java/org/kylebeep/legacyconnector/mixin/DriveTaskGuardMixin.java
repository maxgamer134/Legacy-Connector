package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.spongepowered.asm.mixin.Mixin;

/** In a test run's drive only: a queued task of the server that ends in an error (the game only keeps exceptions) is reported. In a game: nothing. */
@Mixin(BlockableEventLoop.class)
public abstract class DriveTaskGuardMixin {
    @WrapMethod(method = "doRunTask")
    private void legacyconnector$driveGoesOn(Runnable task, Operation<Void> original) {
        try {
            original.call(task);
        } catch (Throwable t) {
            if (!((Object) this instanceof MinecraftServer) || !Drive.guards()) throw t;
            Drive.crashed("-", "server", "queued task", t);
        }
    }
}
