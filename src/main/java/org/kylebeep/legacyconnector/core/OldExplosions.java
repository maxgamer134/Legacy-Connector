package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Explosions an old mod makes. Up to 1.20.1 an explosion's damage was rounded down to a whole number before the entity was hurt (checked in the classes of
 * 1.7.10, 1.12.2, 1.16.5, 1.18.2, 1.19.2 and 1.20.1); 1.21.1 hurts with the fraction. The old rule is for an explosion made by a translated mod's code, or
 * whose source is a translated mod's entity; the game's own and newer mods' explosions keep the game's rule ({@code ExplosionWholeDamageLegacyMixin}).
 */
public final class OldExplosions {
    private static final String[] GAME = {"net.minecraft.", "net.neoforged.", "org.kylebeep.legacyconnector.", "legacyconnector.", "java.", "jdk.", "sun."};

    /** Whether a class is a translated mod's. A test sets another rule. */
    static Predicate<Class<?>> translated = LegacyCallers::fromTranslatedJar;

    private OldExplosions() {}

    /** Asked where an explosion is made: the nearest code on the stack that is neither the game's nor the layer's decides. */
    public static boolean madeByOldMod(Entity source) {
        if (source != null && translated.test(source.getClass())) return true;
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !ofTheGame(c.getName())).findFirst().map(translated::test).orElse(false));
    }

    static boolean ofTheGame(String name) {
        for (String start : GAME) if (name.startsWith(start)) return true;
        return false;
    }

    public static float whole(float damage) {
        return (float) (int) damage;
    }
}
