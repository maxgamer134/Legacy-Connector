package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Arrays;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Whether a mod's mixin put code of its own into one of the layer's 1.12.2 classes. Some mods register no model loader and no renderer: their mixins sit in the
 * game's own reader, atlas or renderer. The modern game does that work here, so those classes are only asked where a mod waits in them.
 */
public final class MixedIn1122 {
    private static final String MERGED = "org.spongepowered.asm.mixin.transformer.meta.MixinMerged";
    /** The name Mixin gives the method of an injector: {@code handler$zza000$name}, {@code redirect$bbc001$mod$name}. */
    private static final Pattern INJECTOR = Pattern.compile("[A-Za-z]+\\$[a-z]{3}[0-9a-z]{3}\\$.+");

    private MixedIn1122() {}

    private static final ClassValue<String[]> CODE = new ClassValue<>() {
        @Override
        protected String[] computeValue(Class<?> type) {
            try {
                return Arrays.stream(Declared.methods(type)).filter(m -> Arrays.stream(m.getDeclaredAnnotations()).anyMatch(MixedIn1122::ofMod))
                        .map(java.lang.reflect.Method::getName).distinct().toArray(String[]::new);
            } catch (RuntimeException | LinkageError e) {
                return new String[0];
            }
        }
    };

    private static boolean ofMod(java.lang.annotation.Annotation a) {
        if (!a.annotationType().getName().equals(MERGED)) return false;
        try {
            return a.annotationType().getMethod("mixin").invoke(a) instanceof String mixin && !mixin.startsWith("org.kylebeep.");
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether an injector of a mod's mixin is in the class, or one of {@code methods} was overwritten by it. Accessors and fields a mixin adds are no code that
     * waits to be asked.
     */
    public static boolean in(Class<?> type, String... methods) {
        for (String name : CODE.get(type)) if (isInjector(name) || Arrays.asList(methods).contains(name)) return true;
        return false;
    }

    static boolean isInjector(String method) {
        return INJECTOR.matcher(method).matches();
    }
}
