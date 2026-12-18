package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.Entities1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.16's {@code LivingEntity.flyingSpeed} field (the speed of a living entity's movement in the air, 0.02 by default; mods' flying mobs set it every
 * tick): 1.19.4 replaced it with the {@code getFlyingSpeed()} method. A value a 1.16 mod wrote ({@link Entities1165#setFlyingSpeed}) is kept on the entity
 * and answers that method; an entity nobody wrote keeps the 1.21.1 answer. A read gives the current answer either way.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFlyingSpeed1165Mixin implements Entities1165.FlyingSpeed {
    @Unique
    private float legacyconnector$flyingSpeed = Float.NaN;

    @Shadow
    protected abstract float getFlyingSpeed();

    @Override
    public float legacyconnector$flyingSpeed() {
        return getFlyingSpeed();
    }

    @Override
    public void legacyconnector$setFlyingSpeed(float speed) {
        legacyconnector$flyingSpeed = speed;
    }

    @Inject(method = "getFlyingSpeed", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$legacyFlyingSpeed(CallbackInfoReturnable<Float> cir) {
        if (!Float.isNaN(legacyconnector$flyingSpeed)) cir.setReturnValue(legacyconnector$flyingSpeed);
    }
}
