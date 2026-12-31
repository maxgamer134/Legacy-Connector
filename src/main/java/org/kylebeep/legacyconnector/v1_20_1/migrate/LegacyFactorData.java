package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 1.20.1's {@code MobEffectInstance.FactorData} (the loader maps the class name to this one): the blend state of a fading effect (the darkness effect).
 * 1.21.1 computes its own blend in {@code MobEffectInstance.getBlendFactor}; this object runs beside it on every instance that has one
 * ({@link FactorData1201}), for the mods that make, read or save it.
 */
public class LegacyFactorData {
    public int paddingDuration;
    public float factorStart;
    public float factorTarget;
    public float factorCurrent;
    public int ticksActive;
    public float factorPreviousFrame;
    public boolean hadEffectLastTick;
    /** Client: the layer took the effect for faded in, since the packet did not say ({@link FactorData1201#settle}). */
    boolean guessed;

    /** 1.20.1's {@code FactorData.CODEC} (same field names as the old effect NBT). */
    public static final com.mojang.serialization.Codec<LegacyFactorData> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT.fieldOf("padding_duration").forGetter(d -> d.paddingDuration),
            com.mojang.serialization.Codec.FLOAT.fieldOf("factor_start").orElse(0.0F).forGetter(d -> d.factorStart),
            com.mojang.serialization.Codec.FLOAT.fieldOf("factor_target").orElse(1.0F).forGetter(d -> d.factorTarget),
            com.mojang.serialization.Codec.FLOAT.fieldOf("factor_current").orElse(0.0F).forGetter(d -> d.factorCurrent),
            net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT.fieldOf("ticks_active").orElse(0).forGetter(d -> d.ticksActive),
            com.mojang.serialization.Codec.FLOAT.fieldOf("factor_previous_frame").orElse(0.0F).forGetter(d -> d.factorPreviousFrame),
            com.mojang.serialization.Codec.BOOL.fieldOf("had_effect_last_tick").orElse(false).forGetter(d -> d.hadEffectLastTick)
    ).apply(i, LegacyFactorData::new));

    public LegacyFactorData(int paddingDuration, float factorStart, float factorTarget, float factorCurrent, int ticksActive, float factorPreviousFrame,
            boolean hadEffectLastTick) {
        this.paddingDuration = paddingDuration;
        this.factorStart = factorStart;
        this.factorTarget = factorTarget;
        this.factorCurrent = factorCurrent;
        this.ticksActive = ticksActive;
        this.factorPreviousFrame = factorPreviousFrame;
        this.hadEffectLastTick = hadEffectLastTick;
    }

    /** 1.20.1's {@code FactorData(paddingDuration)}. */
    public LegacyFactorData(int paddingDuration) {
        this(paddingDuration, 0.0F, 1.0F, 0.0F, 0, 0.0F, false);
    }

    public LegacyFactorData() {
        this(0, 0.0F, 1.0F, 0.0F, 0, 0.0F, false);
    }

    public void tick(MobEffectInstance instance) {
        this.factorPreviousFrame = this.factorCurrent;
        boolean has = !instance.endsWithin(this.paddingDuration);
        this.ticksActive++;
        if (this.hadEffectLastTick != has) {
            this.hadEffectLastTick = has;
            this.ticksActive = 0;
            this.factorStart = this.factorCurrent;
            this.factorTarget = has ? 1.0F : 0.0F;
        }
        float f = Mth.clamp((float) this.ticksActive / (float) this.paddingDuration, 0.0F, 1.0F);
        this.factorCurrent = Mth.lerp(f, this.factorStart, this.factorTarget);
    }

    public float getFactor(LivingEntity entity, float partialTick) {
        if (entity.isRemoved()) this.factorPreviousFrame = this.factorCurrent;
        return Mth.lerp(partialTick, this.factorPreviousFrame, this.factorCurrent);
    }
}
