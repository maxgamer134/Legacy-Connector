package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.damagesource.DamageSource;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ChangedDamage1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A damage source of the game keeps what a legacy mod changed on it ({@link ChangedDamage1192}). */
@Mixin(DamageSource.class)
public abstract class DamageSourceChanged1192Mixin implements ChangedDamage1192 {
    @Unique
    private int legacyconnector$changed;

    @Override
    public int lc$changed() {
        return legacyconnector$changed;
    }

    @Override
    public void lc$changed(int flags) {
        legacyconnector$changed = flags;
    }

    /** Damage that armour or potions do not stop made nobody hungry. */
    @ModifyReturnValue(method = "getFoodExhaustion", at = @At("RETURN"))
    private float legacyconnector$exhaustion(float exhaustion) {
        return (legacyconnector$changed & (ARMOR | MAGIC_TOO)) != 0 ? 0.0F : exhaustion;
    }

    @ModifyReturnValue(method = "scalesWithDifficulty", at = @At("RETURN"))
    private boolean legacyconnector$scales(boolean scales) {
        return scales || (legacyconnector$changed & DIFFICULTY) != 0;
    }
}
