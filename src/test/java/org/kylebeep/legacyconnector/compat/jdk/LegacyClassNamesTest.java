package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import org.junit.jupiter.api.Test;

/** The names old mods are told for the game's classes. */
class LegacyClassNamesTest {
    /** Stands for a class of the layer that wraps something of the game. */
    static class Wrapper extends ItemArmor {
        Wrapper() {
            super(ArmorMaterial.LEATHER, 0, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST);
        }
    }

    @Test
    void theOriginalNames() {
        assertEquals("net.minecraft.item.ItemArmor", LegacyClassNames.getName(ItemArmor.class));
        assertEquals("net.minecraft.item.ItemArmor$ArmorMaterial", LegacyClassNames.getName(ItemArmor.ArmorMaterial.class));
        assertEquals("net.minecraft.item.ItemArmor.ArmorMaterial", LegacyClassNames.getCanonicalName(ItemArmor.ArmorMaterial.class));
        assertEquals("class net.minecraft.item.ItemArmor", LegacyClassNames.toString(ItemArmor.class));
        assertEquals("[[Lnet.minecraft.item.ItemArmor;", LegacyClassNames.getName(ItemArmor[][].class));
        assertEquals("net.minecraft.item.ItemArmor[]", LegacyClassNames.getTypeName(ItemArmor[].class));
        assertEquals("net.minecraft.item", LegacyClassNames.getName(ItemArmor.class.getPackage()));
        assertEquals("net.minecraft.item.Item", LegacyClassNames.getName(legacyconnector.v1_7_10.net.minecraft.item.Item.class));
        assertEquals("net.minecraft.item.Item", LegacyClassNames.getClassName(new StackTraceElement("legacyconnector.v1_12_2.net.minecraft.item.Item", "a", null, 1)));
    }

    @Test
    void aWrapperIsWhatItStandsFor() {
        assertEquals("net.minecraft.item.ItemArmor", LegacyClassNames.getName(Wrapper.class));
        assertEquals("ItemArmor", LegacyClassNames.getSimpleName(Wrapper.class));
    }

    @Test
    void otherClassesAnswerAsTheyAre() {
        for (Class<?> c : new Class<?>[] {String.class, int.class, int[].class, String[].class, LegacyClassNamesTest.class, Runnable.class}) {
            assertEquals(c.getName(), LegacyClassNames.getName(c));
            assertEquals(c.getSimpleName(), LegacyClassNames.getSimpleName(c));
            assertEquals(c.toString(), LegacyClassNames.toString(c));
        }
        assertNull(LegacyClassNames.getCanonicalName(new Object() {}.getClass()));
        assertThrows(NullPointerException.class, () -> LegacyClassNames.getName((Class<?>) null));
    }

    @Test
    void whoIsToldThem() {
        for (String v : new String[] {"1.7.2", "1.7.10", "1.8.9", "1.9", "1.10.2", "1.12.2"}) assertTrue(LegacyClassNames.toldOriginals(v), v);
        for (String v : new String[] {"", "1.6.4", "1.2.5", "1.13.2", "1.20.1", "b1.7.3"}) assertFalse(LegacyClassNames.toldOriginals(v), v);
        String old = "legacyconnector.v1_12_2.net.minecraft.item.Item";
        assertSame(old, LegacyClassNames.saved(old), "the layer itself reads what was saved");
        assertSame("plain", LegacyClassNames.saved("plain"));
        assertNull(LegacyClassNames.saved(null));
    }

    @Test
    void textsWithoutTheLayersPackages() {
        assertEquals("kotlin.collections.List<net.minecraft.item.Item>", LegacyClassNames.withoutRoots("kotlin.collections.List<legacyconnector.v1_12_2.net.minecraft.item.Item>"));
        assertSame("plain", LegacyClassNames.withoutRoots("plain"));
        assertNull(LegacyClassNames.withoutRoots(null), "a Kotlin class without a qualified name");
    }

    @Test
    void theOldNamesFindTheClasses() {
        assertSame(ItemArmor.class, ReflectionCompat.gameClass1122("net.minecraft.item.ItemArmor"));
        assertSame(legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.class, ReflectionCompat.gameClass1710("net.minecraft.item.ItemArmor"));
        assertNull(ReflectionCompat.gameClass1122("net.minecraft.world.entity.Entity"), "that version had none of the name");
    }
}
