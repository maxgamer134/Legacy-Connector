package org.kylebeep.legacyconnector.v1_13_2.world;

import java.util.BitSet;
import java.util.Random;
import net.minecraft.world.level.LevelAccessor;

/** 1.13.2's {@code UnderwaterCanyonWorldCarver}: ravines below the sea, never stopped by water ({@link Underwater1132}); as read in its bytecode. */
public class UnderwaterCanyonWorldCarver1132 extends CanyonWorldCarver1132 {
    public UnderwaterCanyonWorldCarver1132() {
        field_202531_g = Underwater1132.blocks(false);
    }

    @Override
    protected boolean func_202516_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, double horizontal, double vertical,
            BitSet mask) {
        Random random = new Random(seed + chunkX + chunkZ);
        Box box = Box.of(chunkX, chunkZ, x, y, z, horizontal, vertical, 248);
        if (box == null || !box.valid()) return false;
        boolean carved = false;
        for (int localX = box.minX(); localX < box.maxX(); localX++) {
            double dx = (localX + chunkX * 16 + 0.5 - x) / horizontal;
            for (int localZ = box.minZ(); localZ < box.maxZ(); localZ++) {
                double dz = (localZ + chunkZ * 16 + 0.5 - z) / horizontal;
                if (dx * dx + dz * dz >= 1.0) continue;
                for (int blockY = box.maxY(); blockY > box.minY(); blockY--) {
                    double dy = (blockY - 0.5 - y) / vertical;
                    // the original asks a table of its own that nothing fills, so the width of a layer never counts
                    if (dy * dy / 6.0 >= 1.0 || blockY >= level.getSeaLevel()) continue;
                    carved |= Underwater1132.take(this, level, mask, random, localX, blockY, localZ, chunkX, chunkZ);
                }
            }
        }
        return carved;
    }
}
