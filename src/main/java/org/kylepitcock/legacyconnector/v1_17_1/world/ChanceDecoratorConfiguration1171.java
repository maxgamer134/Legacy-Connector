package org.kylepitcock.legacyconnector.v1_17_1.world;

/** 1.17's {@code ChanceDecoratorConfiguration}: once every {@code chance} times on average. */
public class ChanceDecoratorConfiguration1171 implements DecoratorConfiguration1171 {
    public final int chance;

    /** The 1.17 codec (mods build their decorators with it). */
    public static final com.mojang.serialization.Codec<ChanceDecoratorConfiguration1171> CODEC = com.mojang.serialization.Codec.intRange(0, 256)
            .fieldOf("chance").xmap(ChanceDecoratorConfiguration1171::new, c -> c.chance).codec();


    public ChanceDecoratorConfiguration1171(int chance) {
        this.chance = chance;
    }
}
