package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.EventHooks;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.spongepowered.asm.mixin.Mixin;

/**
 * In a test run with the driver only: a listener of the level or server tick event that throws is reported and the rest of the tick runs. In a
 * game: nothing. (Entity and player tick events are posted inside the entity's tick, which is guarded itself.)
 */
@Mixin(EventHooks.class)
public abstract class DriveTickEventGuardMixin {
    @WrapMethod(method = "fireLevelTickPre")
    private static void legacyconnector$levelTickStarts(Level level, BooleanSupplier hasTime, Operation<Void> original) {
        try {
            original.call(level, hasTime);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            Drive.crashed("-", "level", "tick event", t);
        }
    }

    @WrapMethod(method = "fireLevelTickPost")
    private static void legacyconnector$levelTickEnds(Level level, BooleanSupplier hasTime, Operation<Void> original) {
        try {
            original.call(level, hasTime);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            Drive.crashed("-", "level", "tick event", t);
        }
    }

    @WrapMethod(method = "fireServerTickPre")
    private static void legacyconnector$serverTickStarts(BooleanSupplier hasTime, MinecraftServer server, Operation<Void> original) {
        try {
            original.call(hasTime, server);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            Drive.crashed("-", "server", "tick event", t);
        }
    }

    @WrapMethod(method = "fireServerTickPost")
    private static void legacyconnector$serverTickEnds(BooleanSupplier hasTime, MinecraftServer server, Operation<Void> original) {
        try {
            original.call(hasTime, server);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            Drive.crashed("-", "server", "tick event", t);
        }
    }
}
