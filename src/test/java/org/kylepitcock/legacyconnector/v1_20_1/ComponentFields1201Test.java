package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.ComponentFields1201;
import legacyconnector.v1_20_1.Early1201;
import org.junit.jupiter.api.Test;

/** Item fields that became default data components, reached by reflection (Minecraft classes cannot be initialised here: names and the pure rules). */
class ComponentFields1201Test {
    private static final String ITEM = "net.minecraft.world.item.Item";

    @Test
    void itemDurabilityAndStackSizeNamesAreStandIns() {
        assertEquals(ComponentFields1201.MAX_DAMAGE, ComponentFields1201.standInName(ITEM, "maxDamage"));
        assertEquals(ComponentFields1201.MAX_DAMAGE, ComponentFields1201.standInName(ITEM, "f_41371_"));
        assertEquals(ComponentFields1201.MAX_STACK_SIZE, ComponentFields1201.standInName(ITEM, "maxStackSize"));
        assertEquals(ComponentFields1201.MAX_STACK_SIZE, ComponentFields1201.standInName(ITEM, "f_41370_"));
        assertNull(ComponentFields1201.standInName(ITEM, "rarity"));
        // a subclass's getDeclaredField never had the field: no stand-in either
        assertNull(ComponentFields1201.standInName("net.minecraft.world.item.SwordItem", "maxDamage"));
        assertNull(ComponentFields1201.find(String.class, "maxDamage"));
    }

    @Test
    void ordinaryReflectionIsUntouched() throws Exception {
        Holder h = new Holder();
        Field f = Early1201.classGetDeclaredField(Holder.class, "count");
        assertFalse(ComponentFields1201.isStandIn(f));
        f.setAccessible(true);   // the helper is the caller reflection checks, as for every rewritten Field call
        Early1201.fieldSetInt(f, h, 7);
        assertEquals(7, Early1201.fieldGetInt(f, h));
        Early1201.fieldSet(f, h, 9);
        assertEquals(9, Early1201.fieldGet(f, h));
        assertThrows(NoSuchFieldException.class, () -> Early1201.classGetDeclaredField(Holder.class, "maxDamage"));
    }

    @Test
    void durabilityWriteMakesTheItemDamageableAndUnstackable() {
        Map<String, Integer> out = ComponentFields1201.resolve(null, 64, false, 250, null);
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put(ComponentFields1201.MAX_DAMAGE, 250);
        expected.put("damage", 0);
        expected.put(ComponentFields1201.MAX_STACK_SIZE, 1);
        assertEquals(expected, out);
        // a tool's durability scaled down (the common case): only max_damage changes
        assertEquals(Map.of(ComponentFields1201.MAX_DAMAGE, 125), ComponentFields1201.resolve(250, 1, true, 125, null));
    }

    @Test
    void zeroDurabilityRemovesTheComponents() {
        Map<String, Integer> out = ComponentFields1201.resolve(250, 1, true, 0, null);
        assertTrue(out.containsKey(ComponentFields1201.MAX_DAMAGE));
        assertNull(out.get(ComponentFields1201.MAX_DAMAGE));
        assertTrue(out.containsKey("damage"));
        assertNull(out.get("damage"));
        assertEquals(Map.of(), ComponentFields1201.resolve(null, 64, false, 0, null));
    }

    @Test
    void stackSizeIsClampedAndKeptAtOneOnDamageableItems() {
        assertEquals(Map.of(ComponentFields1201.MAX_STACK_SIZE, 99), ComponentFields1201.resolve(null, 64, false, null, 128));
        assertEquals(Map.of(ComponentFields1201.MAX_STACK_SIZE, 16), ComponentFields1201.resolve(null, 64, false, null, 16));
        assertEquals(Map.of(), ComponentFields1201.resolve(100, 1, true, null, 64));
        assertEquals(Map.of(), ComponentFields1201.resolve(null, 64, false, null, 64));
    }

    @Test
    void legacyRequirementArraysBecomeLists() throws Exception {
        var m = org.kylepitcock.legacyconnector.v1_20_1.migrate.AdvancementCompat.class.getDeclaredMethod("requirementLists", String[][].class);
        m.setAccessible(true);
        assertEquals(List.of(List.of("a", "b"), List.of("c")), m.invoke(null, (Object) new String[][] {{"a", null, "b"}, null, {"c"}}));
        assertEquals(List.of(), m.invoke(null, (Object) null));
    }

    static final class Holder {
        int count;
    }
}
