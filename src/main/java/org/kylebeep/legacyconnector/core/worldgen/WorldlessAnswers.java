package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.BooleanSupplier;

/** What a mod's world provider says before it has a world. */
public final class WorldlessAnswers {
    private WorldlessAnswers() {}

    /**
     * The provider's answer; yes, the old base class's own, from one that looks at its world for it. Only this answer is missing then: the provider was
     * made, and what it says of its sky, light and water counts. In a world the running provider is asked again.
     */
    public static boolean yes(BooleanSupplier question) {
        try {
            return question.getAsBoolean();
        } catch (RuntimeException | LinkageError needsAWorld) {
            return true;
        }
    }
}
