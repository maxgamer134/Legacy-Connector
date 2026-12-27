package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.core.SolidBoxes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Lithium 0.15 and Radium 0.13, mod ids "lithium" and "radium"; not legacy code): they gather the solid entities of a movement themselves, each with its
 * whole box, not through {@code getEntityCollisions}. A solid legacy entity has the box its class answers here too ({@link SolidBoxes}).
 */
@Pseudo
@Mixin(targets = {"net.caffeinemc.mods.lithium.common.entity.LithiumEntityCollisions", "me.jellysquid.mods.lithium.common.entity.LithiumEntityCollisions"}, remap = false)
public abstract class SolidBoxesLithiumMixin {
    @WrapOperation(method = "appendEntityCollisions", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"),
            require = 0, remap = false)
    private static AABB legacyconnector$ownBox(Entity solid, Operation<AABB> original) {
        return SolidBoxes.box(solid, original.call(solid));
    }
}
