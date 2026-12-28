package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyProjectile1152;
import org.spongepowered.asm.mixin.Mixin;

/** The entities that implemented 1.15.2's {@code Projectile} interface ({@link LegacyProjectile1152}); its method is their own {@code shoot}. */
@Mixin({AbstractArrow.class, ThrowableProjectile.class, LlamaSpit.class, FireworkRocketEntity.class})
public abstract class OldProjectile1152Mixin implements LegacyProjectile1152 {
}
