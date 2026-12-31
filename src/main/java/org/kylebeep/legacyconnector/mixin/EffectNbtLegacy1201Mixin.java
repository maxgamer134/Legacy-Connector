package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EffectNbt1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FactorData1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Up to 1.20.1 an effect wrote its details into a tag in {@code writeDetailsTo} and was read in {@code loadSpecifiedEffect}, where mods keep data of their
 * own ({@code E} rows of mixin-targets.tsv). 1.21.1's codec does that work first; the hidden effect inside comes before the one that holds it, as it did.
 */
@Mixin(value = MobEffectInstance.class, priority = 100)
public abstract class EffectNbtLegacy1201Mixin implements EffectNbt1201.Details {
    @Shadow
    private MobEffectInstance hiddenEffect;

    @Shadow
    public abstract Holder<MobEffect> getEffect();

    private void writeDetailsTo(CompoundTag tag) {
    }

    private static MobEffectInstance loadSpecifiedEffect(MobEffect effect, CompoundTag tag) {
        return EffectNbt1201.read();
    }

    @Override
    public void legacyconnector$written(CompoundTag tag) {
        if (hiddenEffect != null && tag.contains("hidden_effect", Tag.TAG_COMPOUND)) {
            ((EffectNbt1201.Details) hiddenEffect).legacyconnector$written(tag.getCompound("hidden_effect"));
        }
        FactorData1201.write((MobEffectInstance) (Object) this, tag);
        this.writeDetailsTo(tag);
    }

    @Override
    public MobEffectInstance legacyconnector$read(CompoundTag tag) {
        if (hiddenEffect != null && tag.contains("hidden_effect", Tag.TAG_COMPOUND)) {
            hiddenEffect = ((EffectNbt1201.Details) hiddenEffect).legacyconnector$read(tag.getCompound("hidden_effect"));
        }
        FactorData1201.read((MobEffectInstance) (Object) this, tag);
        EffectNbt1201.read((MobEffectInstance) (Object) this);
        return loadSpecifiedEffect(this.getEffect().value(), tag);
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void legacyconnector$saved(CallbackInfoReturnable<Tag> cir) {
        if (cir.getReturnValue() instanceof CompoundTag tag) this.legacyconnector$written(tag);
    }

    @Inject(method = "load", at = @At("RETURN"), cancellable = true)
    private static void legacyconnector$loaded(CompoundTag tag, CallbackInfoReturnable<MobEffectInstance> cir) {
        if (cir.getReturnValue() != null) cir.setReturnValue(((EffectNbt1201.Details) cir.getReturnValue()).legacyconnector$read(tag));
    }
}
