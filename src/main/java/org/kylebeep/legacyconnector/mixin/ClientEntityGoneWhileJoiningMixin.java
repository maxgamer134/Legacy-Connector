package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An entity a mod removed in its join event, without cancelling it, does not lie in the client's world. {@code World.spawnEntity} of 1.7.10 and 1.12.2 added
 * it and {@code World.updateEntities} threw it out before its first tick; today's client never looks at a removed entity again, and drew it for good.
 */
@Mixin(ClientLevel.class)
public abstract class ClientEntityGoneWhileJoiningMixin {
    @Inject(method = "addEntity", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/entity/TransientEntitySectionManager;addEntity(Lnet/minecraft/world/level/entity/EntityAccess;)V"))
    private void legacyconnector$goneWhileJoining(Entity entity, CallbackInfo ci) {
        if (entity.isRemoved()) ci.cancel();
    }
}
