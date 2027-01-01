package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@code valueOf} of an enum mods extend: they ask with the name they passed to {@code create}, the constant carries the declared field name. */
class EnumBindValueOfTest {
    enum Pose { ITEM, MYMOD_SPEAR, OTHER_SPEAR, OTHER_WAVE, MYMOD_ITEM, MYMOD_throw }

    private static final String TYPE = Pose.class.getName().replace('.', '/');
    private static final Map<String, String> NAMES = Map.of(TYPE + "\tMYMOD_SPEAR", "SPEAR", TYPE + "\tOTHER_SPEAR", "SPEAR", TYPE + "\tOTHER_WAVE", "WAVE",
            TYPE + "\tMYMOD_ITEM", "ITEM", TYPE + "\tMYMOD_throw", "throw");

    private static Pose ask(String name, String modId) {
        return EnumBind.valueOf(name, Pose.class, modId, NAMES);
    }

    @Test
    void aModFindsItsOwnConstantFirst() {
        assertSame(Pose.MYMOD_SPEAR, ask("SPEAR", "mymod"));
        assertSame(Pose.OTHER_SPEAR, ask("SPEAR", "other"));
        assertSame(Pose.MYMOD_throw, ask("throw", "mymod"));
        assertSame(Pose.MYMOD_ITEM, ask("ITEM", "mymod"), "Forge's lookup answered the constant created last");
    }

    @Test
    void thenTheEnumsOwnThenAnotherMods() {
        assertSame(Pose.ITEM, ask("ITEM", "third"));
        assertSame(Pose.OTHER_WAVE, ask("WAVE", "mymod"));
        assertSame(Pose.OTHER_WAVE, ask("OTHER_WAVE", "mymod"), "a declared name works as it is");
    }

    @Test
    void aNameNobodyHasIsRefusedAsBefore() {
        assertThrows(IllegalArgumentException.class, () -> ask("FLY", "mymod"));
        assertThrows(IllegalArgumentException.class, () -> ask("", "mymod"));
        assertThrows(NullPointerException.class, () -> ask(null, "mymod"));
    }

    /** The same rule as the loader's {@code EnumExtensions1201.fieldName}. */
    @Test
    void theFieldOfANameIsTheOneTheLoaderDeclares() {
        for (String[] c : new String[][] {{"SPEAR", "mymod"}, {"MyMod_X", "mymod"}, {"A-B", "my_mod"}, {"enchanted/forest", "twilightforest"}}) {
            assertEquals(org.kylebeep.legacyconnector.loader.transform.EnumExtensions1201.fieldName(c[1], c[0]), EnumBind.field(c[0], c[1]));
        }
    }
}
