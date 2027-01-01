package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The slot names of 1.20.1's {@code /item} command as its map had them, numbered as the game's entities number them today. */
class SlotNames1201Test {
    @Test
    void theSlotsOf1201() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var slots = CommandArgCompat.slots(null);
        // container 54, hotbar 9, inventory 27, enderchest 27, villager 8, horse 15, weapon 3, armor 4, horse's saddle, armor and chest
        assertEquals(54 + 9 + 27 + 27 + 8 + 15 + 3 + 4 + 3, slots.size());
        assertEquals(0, slots.get("hotbar.0"));
        assertEquals(35, slots.get("inventory.26"));
        assertEquals(226, slots.get("enderchest.26"));
        assertEquals(98, slots.get("weapon"));
        assertEquals(98, slots.get("weapon.mainhand"));
        assertEquals(99, slots.get("weapon.offhand"));
        assertEquals(103, slots.get("armor.head"));
        assertEquals(400, slots.get("horse.saddle"));
        assertEquals(net.minecraft.world.entity.EquipmentSlot.BODY.getIndex(105), slots.get("horse.armor"), "the number an entity answers today");
    }
}
