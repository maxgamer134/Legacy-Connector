package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PortalOverride1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated 1.20.1 entity with its own {@code changeDimension(level, teleporter)} is asked when a portal moves it ({@link PortalOverride1201}). */
@Mixin(Entity.class)
public abstract class EntityOwnTravel1201Mixin {
    @WrapOperation(method = "handlePortal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;"))
    private Entity legacyconnector$ownTravel(Entity entity, DimensionTransition transition, Operation<Entity> original) {
        return PortalOverride1201.travel(entity, transition, () -> original.call(entity, transition));
    }
}
