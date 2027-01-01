package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.v1_12_2.entity.PortalTravel1122;
import org.kylebeep.legacyconnector.v1_7_10.entity.PortalTravel1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An old mod's entity with its own way to travel is asked before a portal takes it away ({@link PortalTravel1710}, {@link PortalTravel1122}). */
@Mixin(Entity.class)
public abstract class EntityAskedToTravelMixin {
    @WrapOperation(method = "handlePortal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/PortalProcessor;getPortalDestination(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)"
                    + "Lnet/minecraft/world/level/portal/DimensionTransition;"))
    private DimensionTransition legacyconnector$asked(PortalProcessor process, ServerLevel level, Entity entity, Operation<DimensionTransition> original) {
        Supplier<DimensionTransition> destination = () -> original.call(process, level, entity);
        return PortalTravel1710.asked(process.portal, level, entity, destination) || PortalTravel1122.asked(process.portal, level, entity, destination)
                ? null : destination.get();
    }
}
