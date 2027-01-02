package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.FlatLevelSource;

/**
 * Where a flat world's ground is, as the old {@code WorldType.getMinimumSpawnHeight} says it: one above the top layer. 1.7.10 answered 4,
 * which is that of its own flat world (bottom 0, four layers); a modern flat world starts at -64, so its ground is at -61 and everything a mod
 * compared with "4 or higher" was far above it: The Lord of the Rings' villages placed no building on it.
 */
public final class FlatGround {
    private FlatGround() {}

    /** The modern y of the first free block of a flat world ({@code level} may be null: the old answer, 4). */
    public static int spawnHeight(LevelAccessor level) {
        if (level == null || level.getMinBuildHeight() >= 0) return 4;
        if (level instanceof ServerLevelAccessor server
                && server.getLevel().getChunkSource().getGenerator() instanceof FlatLevelSource flat) {
            return flat.getSpawnHeight(level);
        }
        return level.getMinBuildHeight() + 4; // a client level, or a mod's own flat dimension: the default four layers
    }
}
