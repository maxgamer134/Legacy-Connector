package org.kylebeep.legacyconnector.mixin;

import java.util.Optional;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FactorData1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFactorData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An effect's running fade data of 1.20.1 ({@link FactorData1201}), under the old field's name: accessors of legacy mods read it
 * ({@code PUT_BACK_FIELDS} of the loader's {@code Mixin1201}). {@code EffectNbtLegacy1201Mixin} saves and reads it.
 */
@Mixin(value = MobEffectInstance.class, priority = 100)
public abstract class EffectFactorData1201Mixin implements FactorData1201.Carrier {
    private Optional<LegacyFactorData> factorData;

    @Inject(method = {"<init>(Lnet/minecraft/core/Holder;IIZZZLnet/minecraft/world/effect/MobEffectInstance;)V",
            "<init>(Lnet/minecraft/world/effect/MobEffectInstance;)V"}, at = @At("RETURN"))
    private void legacyconnector$newData(CallbackInfo ci) {
        factorData = FactorData1201.create(((MobEffectInstance) (Object) this).getEffect().value());
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void legacyconnector$countData(LivingEntity entity, Runnable onExpiration, CallbackInfoReturnable<Boolean> cir) {
        FactorData1201.tick((MobEffectInstance) (Object) this);
    }

    @Inject(method = "copyBlendState", at = @At("RETURN"))
    private void legacyconnector$goOn(MobEffectInstance before, CallbackInfo ci) {
        FactorData1201.goOn((MobEffectInstance) (Object) this, before);
    }

    @Inject(method = "skipBlending", at = @At("RETURN"))
    private void legacyconnector$settle(CallbackInfo ci) {
        FactorData1201.settle((MobEffectInstance) (Object) this);
    }

    @Override
    public Optional<LegacyFactorData> legacyconnector$factorData() {
        return factorData == null ? Optional.empty() : factorData;
    }

    @Override
    public void legacyconnector$factorData(Optional<LegacyFactorData> data) {
        factorData = data;
    }
}
