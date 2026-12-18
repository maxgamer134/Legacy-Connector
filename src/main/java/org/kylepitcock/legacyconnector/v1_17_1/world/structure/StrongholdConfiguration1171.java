package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 1.16.5's and 1.17.1's {@code StrongholdConfiguration}: the rings strongholds were placed on (distance from the centre, spread, count). 1.18 made it
 * the stronghold's concentric rings placement in its structure set; the vanilla stronghold keeps its own, so these values only answer mods that read
 * them back.
 */
public class StrongholdConfiguration1171 {
    public static final Codec<StrongholdConfiguration1171> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 1023).fieldOf("distance").forGetter(StrongholdConfiguration1171::distance),
            Codec.intRange(0, 1023).fieldOf("spread").forGetter(StrongholdConfiguration1171::spread),
            Codec.intRange(1, 4095).fieldOf("count").forGetter(StrongholdConfiguration1171::count)
    ).apply(i, StrongholdConfiguration1171::new));

    private final int distance;
    private final int spread;
    private final int count;

    public StrongholdConfiguration1171(int distance, int spread, int count) {
        this.distance = distance;
        this.spread = spread;
        this.count = count;
    }

    public int distance() {
        return distance;
    }

    public int spread() {
        return spread;
    }

    public int count() {
        return count;
    }
}
