package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodGetters1122.JUMP}): 1.12.2 coremods change {@code EntityLivingBase.getJumpUpwardsMotion}; the game's jump asks
 * the changed getter. In 1.12.2 only {@code EntityLivingBase.jump} did: a mob with a jump of its own that does not call it (slimes, magma cubes) and a jumping
 * mount took numbers of their own, while the modern ones ask the same method as the jump here. A no-op without such a change.
 */
@CoremodHook
@Mixin(LivingEntity.class)
public abstract class LivingEntityJumpHook1122Mixin extends Entity {
    private LivingEntityJumpHook1122Mixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** While {@code LivingEntity.jumpFromGround} asks for its speed. */
    @Unique
    private boolean legacyconnector$jumping;

    @WrapOperation(method = "jumpFromGround()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getJumpPower()F"), require = 0)
    private float legacyconnector$coremodJumping(LivingEntity self, Operation<Float> original) {
        if (!CoremodGetters1122.JUMP.any()) return original.call(self);
        boolean outer = legacyconnector$jumping;
        legacyconnector$jumping = true;
        try {
            return original.call(self);
        } finally {
            legacyconnector$jumping = outer;
        }
    }

    @ModifyReturnValue(method = "getJumpPower(F)F", at = @At("RETURN"), require = 0)
    private float legacyconnector$coremodJump(float power, float multiplier) {
        return legacyconnector$jumping ? CoremodGetters1122.jumpPower((LivingEntity) (Object) this, multiplier, getBlockJumpFactor(), power) : power;
    }
}
