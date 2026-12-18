package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.world.level.levelgen.placement.CaveSurface;

/** 1.17's {@code CaveDecoratorConfiguration}: the floor or ceiling of a cave, searched up to {@code floorToCeilingSearchRange} blocks. */
public class CaveDecoratorConfiguration1171 implements DecoratorConfiguration1171 {
    public final CaveSurface surface;
    public final int floorToCeilingSearchRange;

    /** The 1.17 codec (mods build their decorators with it). */
    public static final com.mojang.serialization.Codec<CaveDecoratorConfiguration1171> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            CaveSurface.CODEC.fieldOf("surface").forGetter(c -> c.surface),
            com.mojang.serialization.Codec.INT.fieldOf("floor_to_ceiling_search_range").forGetter(c -> c.floorToCeilingSearchRange)
    ).apply(i, CaveDecoratorConfiguration1171::new));


    public CaveDecoratorConfiguration1171(CaveSurface surface, int floorToCeilingSearchRange) {
        this.surface = surface;
        this.floorToCeilingSearchRange = floorToCeilingSearchRange;
    }
}
