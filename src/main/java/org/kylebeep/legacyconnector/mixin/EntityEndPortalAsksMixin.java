package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.core.entity.EndPortalAsks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An entity an old mod held back in an end portal is asked again in the next tick ({@link EndPortalAsks}). */
@Mixin(Entity.class)
public abstract class EntityEndPortalAsksMixin {
    @WrapOperation(method = "handlePortal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/PortalProcessor;getPortalDestination(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)"
                    + "Lnet/minecraft/world/level/portal/DimensionTransition;"))
    private DimensionTransition legacyconnector$journeyStarts(PortalProcessor process, ServerLevel level, Entity entity, Operation<DimensionTransition> original) {
        return EndPortalAsks.destination(process.portal, entity, () -> original.call(process, level, entity),
                () -> process.getPortalDestination(level, entity));
    }

    @WrapOperation(method = "handlePortal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;"))
    private Entity legacyconnector$oldModsAreAskedAgain(Entity entity, DimensionTransition transition, Operation<Entity> original) {
        return EndPortalAsks.move(entity, transition.newLevel() == entity.level(), () -> original.call(entity, transition));
    }

    @Inject(method = "handlePortal", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;pop()V"))
    private void legacyconnector$journeyEnds(CallbackInfo ci) {
        EndPortalAsks.finish((Entity) (Object) this);
    }
}
