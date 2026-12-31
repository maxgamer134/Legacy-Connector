package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** The constants a transformer passes to its hook (ninth column of the hook list) reach the hook; the place's own values go to the other parameters. */
class CoremodHookPassedConstantBindTest {
    private static final String AT = "net/minecraft/inventory/ContainerWorkbench.func_75145_c(Lnet/minecraft/entity/player/EntityPlayer;)Z#";

    public static class Hooks {
        public static int filter(int value, int id) {
            return value + 100 * id;
        }
    }

    @Test
    void theListKeepsTheConstantsAndTwoCallsOfOneMethod() {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(AT + "tail\tmod/Hooks\tat\t(I)V\t\t\t" + AT + "const:7\t\t7");
        index.add(AT + "tail@2\tmod/Hooks\tat\t(I)V\t\t\t" + AT + "const:8\t\t8");
        index.add(AT + "tail\tmod/Hooks\tplain\t()V\t");
        var early = Collections.newSetFromMap(new IdentityHashMap<CoremodSites.Listed, Boolean>());
        assertEquals(List.of("at 7", "at 8", "plain "), index.take(new String[] {AT + "tail"}, early).stream().map(l -> l.name() + " " + l.pushed()).sorted().toList());
        CoremodHookIndex other = new CoremodHookIndex();
        other.add(AT + "tail\tmod/Hooks\tat\t(I)V\t\t\t" + AT + "const:7\t\t7");
        assertEquals(1, other.take(new String[] {AT + "const:7"}, early).size(), "a place written for the old key keeps the hook");
    }

    @Test
    void constantsTakeTheTypesOfTheLastParameters() {
        assertArrayEquals(new Object[] {true, -1.5F, 9L, 'A', "a\tb c", ""},
                CoremodSites.pushed("1 -1.5 9 65 \"a%09b+c \"", new Class<?>[] {Object.class, boolean.class, float.class, long.class, char.class, String.class, Object.class}));
        assertEquals(0, CoremodSites.pushed("", new Class<?>[] {int.class}).length);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theHookGetsItsConstantAndThePlacesValue() throws Throwable {
        Field modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        List<LegacyModRecord> mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        LegacyModRecord rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        try {
            mods.clear();
            mods.add(rec);
            var listed = new CoremodSites.Listed(AT + "tail", Hooks.class.getName().replace('.', '/'), "filter", "(II)I", "", "3");
            Method bind = CoremodSites.class.getDeclaredMethod("bind", CoremodSites.Listed.class, Class[].class, boolean.class, Class.class, String.class);
            bind.setAccessible(true);
            Object bound = bind.invoke(null, listed, new Class<?>[] {int.class}, false, int.class, null);
            assertNotNull(bound, "the place offers one number, the other is the transformer's");
            Method from = bound.getClass().getDeclaredMethod("from");
            Method fixed = bound.getClass().getDeclaredMethod("fixed");
            from.setAccessible(true);
            fixed.setAccessible(true);
            assertArrayEquals(new int[] {0, -1}, (int[]) from.invoke(bound));
            assertEquals(3, ((Object[]) fixed.invoke(bound))[1]);
        } finally {
            mods.clear();
            mods.addAll(previous);
        }
    }
}
