package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.core.SolidBoxes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * MOD COMPAT (Lithium 0.15, Radium 0.13 under the older package name): a movement and the question whether a place is free take the solid entities from here and not from {@code EntityGetter.getEntityCollisions},
 * where {@code EntityGetterSolidBoxesMixin} gives legacy entities the box their class answers. One whose own box is not in the area is not in the way;
 * {@link LithiumSolidBoxesMixin} gives the others their box.
 */
@Pseudo
@Mixin(targets = {"net.caffeinemc.mods.lithium.common.world.WorldHelper", "me.jellysquid.mods.lithium.common.world.WorldHelper"}, remap = false)
public abstract class LithiumSolidEntitiesMixin {
    @ModifyReturnValue(method = "getEntitiesForCollision", at = @At("RETURN"), require = 0, remap = false)
    private static List<Entity> legacyconnector$inTheWay(List<Entity> found, @Local(argsOnly = true) AABB area) {
        return SolidBoxes.reaching(found, area);
    }
}
