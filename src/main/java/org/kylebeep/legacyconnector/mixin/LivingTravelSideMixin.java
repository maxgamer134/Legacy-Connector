package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.Guardian;
import org.kylebeep.legacyconnector.util.TravelSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The server moves an older mod's entity whose class answers {@code isControlledByLocalInstance} itself, as up to 1.19.2 (see {@link TravelSide}): in
 * every {@code travel} of the game that asks it (dolphins and fish still ask {@code isEffectiveAi}).
 */
@Mixin({LivingEntity.class, FlyingMob.class, Turtle.class, Axolotl.class, Allay.class, Frog.class, Drowned.class, Guardian.class})
public abstract class LivingTravelSideMixin {
    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE", target = "isControlledByLocalInstance()Z"), require = 0)
    private boolean legacyconnector$serverMovesToo(boolean steeredHere) {
        return TravelSide.moves((LivingEntity) (Object) this, steeredHere);
    }
}
