package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.v1_7_10.entity.PortalTravel1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A 1.7.10 mod's entity with its own {@code travelToDimension} is asked before a portal takes it away ({@link PortalTravel1710}). */
@Mixin(Entity.class)
public abstract class EntityAskedToTravel1710Mixin {
    @WrapOperation(method = "handlePortal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/PortalProcessor;getPortalDestination(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)"
                    + "Lnet/minecraft/world/level/portal/DimensionTransition;"))
    private DimensionTransition legacyconnector$asked(PortalProcessor process, ServerLevel level, Entity entity, Operation<DimensionTransition> original) {
        return PortalTravel1710.asked(process.portal, level, entity, () -> original.call(process, level, entity)) ? null : original.call(process, level, entity);
    }
}
