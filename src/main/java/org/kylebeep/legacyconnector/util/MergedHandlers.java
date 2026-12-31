package org.kylebeep.legacyconnector.util;

import java.lang.reflect.Method;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/**
 * Whether a mixin merged a method into a class (Mixin marks every one it adds with {@link MixinMerged}). The layer asks it before it routes a
 * question of the modern game through one of its own legacy methods: without a mod's mixin there, the answer stays the game's.
 */
public final class MergedHandlers {
    private static final ClassValue<Boolean> IN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                for (Method m : type.getDeclaredMethods()) if (m.isAnnotationPresent(MixinMerged.class)) return true;
            } catch (LinkageError | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("Cannot tell whether {} carries mixin handlers: {}", type.getName(), e.toString());
            }
            return false;
        }
    };

    private MergedHandlers() {}

    public static boolean in(Class<?> type) {
        return IN.get(type);
    }
}
