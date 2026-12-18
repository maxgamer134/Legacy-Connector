package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.neoforged.fml.common.Mod;
import org.junit.jupiter.api.Test;

/** A translated mod's main class lost its {@code @Mod} to the generated entry class; lookups on the main class (LibX's ModX) answer with the entry's. */
class ModAnnotationCompatTest {
    public static class Main {}

    @Mod("mainmod")
    public static class Main_LcModEntry {}

    public static class Plain {}

    @Deprecated
    public static class Annotated {}

    @Test
    void theEntrysModAnnotationAnswersForItsMainClass() {
        Mod mod = ModAnnotationCompat.getAnnotation(Main.class, Mod.class);
        assertEquals("mainmod", mod.value());
        assertEquals("mainmod", ModAnnotationCompat.getDeclaredAnnotation(Main.class, Mod.class).value());
        assertTrue(ModAnnotationCompat.isAnnotationPresent(Main.class, Mod.class));
    }

    @Test
    void everythingElseIsTheJdksAnswer() {
        assertNull(ModAnnotationCompat.getAnnotation(Plain.class, Mod.class), "no entry class: none");
        assertFalse(ModAnnotationCompat.isAnnotationPresent(Plain.class, Mod.class));
        assertNull(ModAnnotationCompat.getAnnotation(Main.class, Deprecated.class), "only @Mod moved");
        assertTrue(ModAnnotationCompat.isAnnotationPresent(Annotated.class, Deprecated.class));
    }
}
