package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLeashDistance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1's {@code PathfinderMob.tickLeash} told the mob its distance to the leash holder ({@code onLeashDistance(float)}, a hook mods override) after
 * keeping it near the holder and before the distance behaviour; a sitting tamed animal skipped it. 1.21.1 does the same steps in
 * {@code handleLeashAtDistance}, which the sitting animal does not reach either: a mob whose class overrides the 1.20.1 hook gets it there. A horse and a
 * camel have a method of their own that does not call the pathfinder mob's.
 */
@Mixin({PathfinderMob.class, AbstractHorse.class, Camel.class})
public abstract class PathfinderMobLegacyLeashDistance1201Mixin {
    @Inject(method = "handleLeashAtDistance", at = @At("RETURN"))
    private void legacyconnector$legacyLeashDistance(Entity leashHolder, float distance, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LegacyLeashDistance legacy) legacy.onLeashDistance(distance);
    }
}
