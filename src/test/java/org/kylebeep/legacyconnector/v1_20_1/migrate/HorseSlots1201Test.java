package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** The saved chest of a mod's horse: which slot of 1.21.1 each entry comes back to, for lists of 1.20.1, of this build and of earlier builds. */
class HorseSlots1201Test {
    private static final int CHEST = 15;

    private static ListTag list(int... slots) {
        ListTag items = new ListTag();
        for (int slot : slots) {
            CompoundTag item = new CompoundTag();
            item.putByte("Slot", (byte) slot);
            item.putString("id", "item" + slot);
            items.add(item);
        }
        return items;
    }

    /** What AbstractChestedHorse.readAdditionalSaveData does with the list: chest slot to item; an entry out of range is lost, a second one replaces the first. */
    private static Map<Integer, String> load(ListTag items) {
        Map<Integer, String> chest = new TreeMap<>();
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompoundOrEmpty(i);
            int slot = HorseSlots1201.loaded(item.getByteOr("Slot", (byte) 0), items) & 255;
            if (slot < CHEST) chest.put(slot, item.getStringOr("id", ""));
        }
        return chest;
    }

    @Test
    void savedAndLoadedAgainEverySlotStays() {
        for (int slot = 0; slot < CHEST; slot++) {
            byte saved = HorseSlots1201.saved((byte) slot);
            assertEquals(slot + 2, saved);
            assertEquals(slot, HorseSlots1201.loaded(saved, list(saved)));
        }
    }

    @Test
    void aFullChestOf1201ComesBackWhole() {
        int[] slots = new int[CHEST];
        for (int i = 0; i < CHEST; i++) slots[i] = i + 2;
        Map<Integer, String> chest = load(list(slots));
        assertEquals(CHEST, chest.size());
        assertEquals("item2", chest.get(0));
        assertEquals("item16", chest.get(14));
    }

    @Test
    void aListOfAnEarlierBuildWithAnItemInTheFirstTwoSlotsKeepsItsPlaces() {
        assertEquals(Map.of(1, "item1", 7, "item7", 14, "item14"), load(list(1, 7, 14)));
        assertEquals(Map.of(0, "item0", 14, "item14"), load(list(0, 14)));
    }

    /** It cannot be told from a list of 1.20.1: the items move two slots to the front, and none is lost. */
    @Test
    void aListOfAnEarlierBuildWithoutOneMovesByTwoAndLosesNothing() {
        assertEquals(Map.of(0, "item2", 5, "item7", 11, "item13", 12, "item14"), load(list(2, 7, 13, 14)));
        int[] slots = new int[CHEST - 2];
        for (int i = 0; i < slots.length; i++) slots[i] = i + 2;
        assertEquals(CHEST - 2, load(list(slots)).size());
    }

    @Test
    void anEmptyListIsFine() {
        assertEquals(Map.of(), load(list()));
    }
}
