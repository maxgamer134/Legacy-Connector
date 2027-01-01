package org.kylebeep.legacyconnector.compat;

import java.lang.reflect.Field;
import net.minecraft.world.level.BlockAndTintGetter;

/** PACK COMPAT (Sodium 0.8): the part of the world its block renderer draws from ({@code AbstractBlockRenderContext.level}). */
public final class SodiumLevel {
    private static volatile Field level;
    private static volatile boolean failed;

    private SodiumLevel() {}

    /** The world view of a block renderer of Sodium's, or null when it has none now or keeps it elsewhere. */
    public static BlockAndTintGetter of(Object renderer) {
        if (failed) return null;
        try {
            Field found = level;
            if (found == null) level = found = find(renderer.getClass());
            return (BlockAndTintGetter) found.get(renderer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Compat").warn("Sodium's block renderer keeps its world elsewhere: a block renderer an old mod replaced is not asked", e);
            return null;
        }
    }

    private static Field find(Class<?> type) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getName().equals("level") && BlockAndTintGetter.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        throw new NoSuchFieldException("level");
    }
}
