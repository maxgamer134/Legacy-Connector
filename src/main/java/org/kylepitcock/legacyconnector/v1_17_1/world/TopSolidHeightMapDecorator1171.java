package org.kylepitcock.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.Heightmap;

/** 1.16/1.17's {@code TopSolidHeightMapDecorator}: the ocean floor heightmap (mods subclass it for their own heightmap). */
public class TopSolidHeightMapDecorator1171 extends BaseHeightmapDecorator1171<NoneDecoratorConfiguration1171> {
    public TopSolidHeightMapDecorator1171(Codec<NoneDecoratorConfiguration1171> codec) {
        super(codec);
    }

    @Override
    protected Heightmap.Types type(NoneDecoratorConfiguration1171 config) {
        return Heightmap.Types.OCEAN_FLOOR_WG;
    }
}
