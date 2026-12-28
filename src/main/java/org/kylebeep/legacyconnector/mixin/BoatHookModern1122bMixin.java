package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.vehicle.boat.Boat;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesModern1122b.BOAT_UPDATED}): 1.12.2 coremods act at the end of a boat's update with its status
 * ({@code EntityBoat.onUpdate}, 1.21's {@code Boat.tick}, last thing); the out-of-control ticks the hooks see and set are the boat's own. A no-op
 * without such a hook.
 */
@CoremodHook
@Mixin(Boat.class)
public abstract class BoatHookModern1122bMixin {
    @Shadow
    private float outOfControlTicks;
    @Shadow
    private Boat.Status status;

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodModernBoatUpdated(CallbackInfo ci) {
        if (!CoremodSitesModern1122b.BOAT_UPDATED.listed()) return;
        this.outOfControlTicks = CoremodSitesModern1122b.boatUpdated((Boat) (Object) this, this.status, this.outOfControlTicks);
    }
}
