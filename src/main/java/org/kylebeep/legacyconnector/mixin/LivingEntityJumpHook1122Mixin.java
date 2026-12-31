package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodGetters1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodGetters1122.JUMP}): 1.12.2 coremods change {@code EntityLivingBase.getJumpUpwardsMotion}; the game's jump asks
 * the changed getter. A no-op without such a change.
 */
@CoremodHook
@Mixin(LivingEntity.class)
public abstract class LivingEntityJumpHook1122Mixin extends Entity {
    private LivingEntityJumpHook1122Mixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @ModifyReturnValue(method = "getJumpPower(F)F", at = @At("RETURN"), require = 0)
    private float legacyconnector$coremodJump(float power, float multiplier) {
        return CoremodGetters1122.JUMP.any() ? CoremodGetters1122.jumpPower((LivingEntity) (Object) this, multiplier, getBlockJumpFactor(), power) : power;
    }
}
