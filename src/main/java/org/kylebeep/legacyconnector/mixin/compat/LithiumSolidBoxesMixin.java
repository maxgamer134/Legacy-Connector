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
 * MOD COMPAT (Lithium 0.15, Radium 0.13 under the older package name): its own list of a movement's entity collisions took the whole box of a solid entity. A legacy one is solid with the box its class answers
 * ({@link SolidBoxes}): with the whole box nobody walked into an open suit of Fisk's Superheroes (#151). See {@link LithiumSolidEntitiesMixin}.
 */
@Pseudo
@Mixin(targets = {"net.caffeinemc.mods.lithium.common.entity.LithiumEntityCollisions", "me.jellysquid.mods.lithium.common.entity.LithiumEntityCollisions"}, remap = false)
public abstract class LithiumSolidBoxesMixin {
    @WrapOperation(method = "appendEntityCollisions", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;", remap = false))
    private static AABB legacyconnector$ownBox(Entity solid, Operation<AABB> whole) {
        return SolidBoxes.of(solid, whole.call(solid));
    }
}
