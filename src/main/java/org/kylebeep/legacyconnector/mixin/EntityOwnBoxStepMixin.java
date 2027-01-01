package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.OwnBoxShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A step up beside a block whose boxes have rules of their own (a mod's slope) goes as in 1.12.2, see {@link OwnBoxShape#stepped}. */
@Mixin(Entity.class)
public abstract class EntityOwnBoxStepMixin {
    @ModifyReturnValue(method = "collide", at = @At("RETURN"), require = 0)
    private Vec3 legacyconnector$step(Vec3 reached, @Local(argsOnly = true) Vec3 by) {
        return OwnBoxShape.stepped((Entity) (Object) this, by, reached);
    }
}
