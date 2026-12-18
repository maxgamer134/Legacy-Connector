package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.world.level.levelgen.Heightmap;

/** 1.17's {@code HeightmapConfiguration}: the heightmap a decorator puts a position on. */
public class HeightmapConfiguration1171 implements DecoratorConfiguration1171 {
    public final Heightmap.Types heightmap;

    /** The 1.17 codec (mods build their decorators with it). */
    public static final com.mojang.serialization.Codec<HeightmapConfiguration1171> CODEC = Heightmap.Types.CODEC.fieldOf("heightmap")
            .xmap(HeightmapConfiguration1171::new, c -> c.heightmap).codec();


    public HeightmapConfiguration1171(Heightmap.Types heightmap) {
        this.heightmap = heightmap;
    }
}
