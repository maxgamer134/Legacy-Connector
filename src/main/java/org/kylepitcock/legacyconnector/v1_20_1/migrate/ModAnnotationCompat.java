package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.annotation.Annotation;
import net.neoforged.fml.common.Mod;

/**
 * The translator moves a 1.20.1 mod's {@code @Mod} from its main class to a generated entry class ({@code <Main>_LcModEntry}, which constructs the main class
 * inside the load guard), so FML still finds exactly one entry per mod. Libraries that read their mod's annotation from the instance
 * ({@code getClass().getAnnotation(Mod.class)}: LibX's {@code ModX}, so LibX, Mythic Botany and UtilitiX) then found none and stopped with "Mod class has no
 * {@code @Mod} annotation". Translated code's annotation lookups come here (mc-calls rows on {@code java/lang/Class}); a lookup of {@code @Mod} on a class
 * that lost it to its entry answers with the entry's. Every other lookup is the JDK's own.
 */
public final class ModAnnotationCompat {
    private ModAnnotationCompat() {}

    private static final ClassValue<Class<?>> ENTRY = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> type) {
            try {
                Class<?> entry = Class.forName(type.getName() + "_LcModEntry", false, type.getClassLoader());
                return entry.isAnnotationPresent(Mod.class) ? entry : null;
            } catch (ClassNotFoundException | LinkageError e) {
                return null;
            }
        }
    };

    public static <A extends Annotation> A getAnnotation(Class<?> type, Class<A> annotation) {
        A own = type.getAnnotation(annotation);
        if (own != null || annotation != Mod.class) return own;
        Class<?> entry = ENTRY.get(type);
        return entry == null ? null : entry.getAnnotation(annotation);
    }

    public static <A extends Annotation> A getDeclaredAnnotation(Class<?> type, Class<A> annotation) {
        A own = type.getDeclaredAnnotation(annotation);
        if (own != null || annotation != Mod.class) return own;
        Class<?> entry = ENTRY.get(type);
        return entry == null ? null : entry.getDeclaredAnnotation(annotation);
    }

    public static boolean isAnnotationPresent(Class<?> type, Class<? extends Annotation> annotation) {
        return getAnnotation(type, annotation) != null;
    }
}
