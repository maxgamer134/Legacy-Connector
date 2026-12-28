package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArrowKnockback1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The knockback a 1.14 to 1.20.1 mod set on an arrow counts when it hits ({@link ArrowKnockback1201}). */
@Mixin(AbstractArrow.class)
public abstract class ArrowKnockbackLegacy1201Mixin {
    @ModifyVariable(method = "doKnockback", at = @At("STORE"), ordinal = 0, require = 0)
    private double legacyconnector$setKnockback(double enchanted) {
        return ArrowKnockback1201.atHit(this, enchanted);
    }
}
