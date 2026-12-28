package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1's {@code AbstractMinecart.destroy(DamageSource)} (public there) broke the cart and dropped it; 1.21.1 inherits it from {@code VehicleEntity}. Put
 * back as a call of the inherited one ({@code E} row of {@code forward/1.20.1/mixin-targets.tsv}), so mods' injections into it apply.
 */
@Mixin(value = AbstractMinecart.class, priority = 100)
public abstract class MinecartDestroyLegacy1201Mixin extends VehicleEntity {
    protected MinecartDestroyLegacy1201Mixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public void destroy(DamageSource source) {
        super.destroy(source);
    }
}
