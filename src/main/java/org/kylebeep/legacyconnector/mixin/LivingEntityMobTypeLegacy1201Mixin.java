package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.LegacyQueries1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MobTypes1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1's {@code LivingEntity.getMobType()}, which 1.21.1 replaced with entity type tags, put back so that 1.20.1 mods' injections into it have a target
 * ({@code E} row of {@code mixin-targets.tsv}); it answers from the tags ({@code MiscCompat.superMobType}). Where 1.20.1 asked it for an entity whose class
 * does not answer by itself: undead were healed by harming and harmed by healing ({@code isInvertedHealAndHarm}) and ignored poison and regeneration
 * ({@code canBeAffected}). An injection that makes an entity undead therefore acts there too; without one the tags already gave that answer.
 */
@Mixin(value = LivingEntity.class, priority = 100)
public abstract class LivingEntityMobTypeLegacy1201Mixin {
    public LegacyMobType getMobType() {
        return MiscCompat.superMobType((LivingEntity) (Object) this);
    }

    @Inject(method = "isInvertedHealAndHarm", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$legacyUndeadInverted(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && LegacyQueries1201.legacyUndead((LivingEntity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "canBeAffected", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$legacyUndeadEffects(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (effect.is(MobEffects.REGENERATION) || effect.is(MobEffects.POISON))
                && LegacyQueries1201.legacyUndead((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }

    /** 1.20.1's {@code canBreatheUnderwater()}, which mods override (mc-overrides.tsv; 1.21.1's is final). */
    public boolean lc$breathesUnderwater() {
        return MobTypes1201.breathes((LivingEntity) (Object) this);
    }

    /**
     * Undead breathed under water, and so did the classes of the game that said so ({@code canBreatheUnderwater()} of 1.20.1); 1.21.1 asks a type tag. A mod's
     * mob with an answer of its own is asked, and its no counts too.
     */
    @Inject(method = "canBreatheUnderwater", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$legacyBreathing(CallbackInfoReturnable<Boolean> cir) {
        boolean now = cir.getReturnValueZ(), answer = MobTypes1201.breathes(now, MobTypes1201.breathes((LivingEntity) (Object) this), this.lc$breathesUnderwater());
        if (answer != now) cir.setReturnValue(answer);
    }
}
