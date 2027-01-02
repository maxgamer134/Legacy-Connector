package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** The mod a stack is named as coming from (JEI's and Waila's line under a tooltip). */
public final class CreatorMods {
    private CreatorMods() {}

    /** What a legacy {@code getCreatorModId} answered, as the id the game knows that mod by; anything else stays as it was said. */
    /**
     * The mod of a JEI 4 category, as the id to file it under: the modern viewer names a category's mod after its namespace, and JEI 4 let the category
     * say its mod in words (a name, an id, or nothing before 4.5). {@code mods} maps each loaded mod's id to its name. Null when none fits.
     */
    public static String ofCategory(String said, String uid, java.util.Map<String, String> mods) {
        if (said != null && !said.isBlank()) {
            for (var mod : mods.entrySet()) if (mod.getKey().equalsIgnoreCase(said)) return mod.getKey();
            for (var mod : mods.entrySet()) if (said.equalsIgnoreCase(mod.getValue())) return mod.getKey();
        }
        // "mod.page" and "mod:page" are how categories were told apart
        int end = uid.indexOf(':') >= 0 ? uid.indexOf(':') : uid.indexOf('.');
        if (end > 0) for (var mod : mods.entrySet()) if (mod.getKey().equalsIgnoreCase(uid.substring(0, end))) return mod.getKey();
        return null;
    }

    public static String modern(String answered, UnaryOperator<String> modernId, Predicate<String> legacyMod) {
        String modern = modernId.apply(answered);
        return legacyMod.test(modern) ? modern : answered;
    }
}
