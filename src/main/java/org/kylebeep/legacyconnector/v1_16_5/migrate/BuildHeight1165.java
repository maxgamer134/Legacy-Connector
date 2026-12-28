package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The build range behind a position check of a mod for Minecraft 1.17.1 or older, which hard-codes 0..255 ({@code pos.getY() >= 0}); the loader's
 * {@code PosHeightChecks} asks here with what the calling method holds (a level, use context, entity, block entity). A running level answers its
 * own range (-64 to 319 in the overworld); world generation keeps the old range, and so does a caller that holds no level.
 */
public final class BuildHeight1165 {
    private BuildHeight1165() {}

    /** The lowest y (0 up to 1.17.1). */
    public static int bottom(Object context) {
        LevelHeightAccessor h = running(context);
        if (h == null) return 0;
        try {
            return h.getMinY();
        } catch (AbstractMethodError e) {
            return 0; // a mod's own block getter that never declared the 1.17 height methods
        }
    }

    /** A void threshold an entity compares its own height with ({@code posY < 0}), counted from the bottom of the level it is in. */
    public static double shiftBottom(Object entity, double threshold) {
        return threshold + bottom(entity);
    }

    /** One above the highest y (256 up to 1.17.1). */
    public static int top(Object context) {
        LevelHeightAccessor h = running(context);
        if (h == null) return 256;
        try {
            return (h.getMaxY() + 1);
        } catch (AbstractMethodError e) {
            return 256;
        }
    }

    /** The highest y (255 up to 1.17.1). */
    public static int lastY(Object context) {
        return top(context) - 1;
    }

    /** The height of the context's level unless it is a world generation view (a region, a chunk being generated); null without one. */
    private static LevelHeightAccessor running(Object context) {
        LevelHeightAccessor h = Misc1165.heightOf(context);
        if (h instanceof LevelAccessor && !(h instanceof Level)) return null;
        if (h instanceof ChunkAccess && !(h instanceof LevelChunk)) return null;
        return h instanceof BlockGetter || h instanceof Level ? h : null;
    }
}
