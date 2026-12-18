package org.kylepitcock.legacyconnector.v1_17_1.world;

/** 1.17's {@code FrequencyWithExtraChanceDecoratorConfiguration}: {@code count}, or {@code count + extraCount} with chance {@code extraChance}. */
public class FrequencyWithExtraChanceDecoratorConfiguration1171 implements DecoratorConfiguration1171 {
    public final int count;
    public final float extraChance;
    public final int extraCount;

    /** The 1.17 codec (mods build their decorators with it). */
    public static final com.mojang.serialization.Codec<FrequencyWithExtraChanceDecoratorConfiguration1171> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            com.mojang.serialization.Codec.INT.fieldOf("count").forGetter(c -> c.count),
            com.mojang.serialization.Codec.FLOAT.fieldOf("extra_chance").forGetter(c -> c.extraChance),
            com.mojang.serialization.Codec.INT.fieldOf("extra_count").forGetter(c -> c.extraCount)
    ).apply(i, FrequencyWithExtraChanceDecoratorConfiguration1171::new));


    public FrequencyWithExtraChanceDecoratorConfiguration1171(int count, float extraChance, int extraCount) {
        this.count = count;
        this.extraChance = extraChance;
        this.extraCount = extraCount;
    }
}
