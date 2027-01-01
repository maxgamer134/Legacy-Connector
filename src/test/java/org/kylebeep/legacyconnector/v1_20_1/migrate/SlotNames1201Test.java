package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import net.minecraft.commands.arguments.SlotArgument;
import net.minecraft.world.inventory.SlotRange;
import net.minecraft.world.inventory.SlotRanges;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The names and numbers of {@code SlotArgument.SLOTS}, as 1.20.1's class fills its map. */
class SlotNames1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.living();
    }

    @Test
    void theMapHoldsWhatItHeld() {
        Map<String, Integer> slots = SlotNames1201.names();
        // 54 + 9 + 27 + 27 + 8 + 15 numbered ones, three for the hands, four pieces of armour, three of a horse
        assertEquals(150, slots.size());
        Object[][] some = {{"container.0", 0}, {"container.53", 53}, {"hotbar.0", 0}, {"hotbar.8", 8}, {"inventory.0", 9}, {"inventory.26", 35}, {"enderchest.0", 200},
                {"enderchest.26", 226}, {"villager.0", 300}, {"villager.7", 307}, {"horse.0", 500}, {"horse.14", 514}, {"weapon", 98}, {"weapon.mainhand", 98},
                {"weapon.offhand", 99}, {"armor.feet", 100}, {"armor.legs", 101}, {"armor.chest", 102}, {"armor.head", 103}, {"horse.saddle", 400},
                {"horse.armor", 401}, {"horse.chest", 499}};
        for (Object[] s : some) assertEquals(s[1], slots.get((String) s[0]), (String) s[0]);
        assertNull(slots.get("container.54"));
        for (String later : new String[] {"contents", "armor.body", "player.cursor", "player.crafting.0", "weapon.*"}) assertFalse(slots.containsKey(later), later);
        assertSame(slots, SlotNames1201.slots(SlotArgument.slot()));
    }

    /** Every name and number of the field, read out of the running class of 1.16.5, 1.18.2 and 1.20.1: the three are the same. */
    @Test
    void everyNameHasTheOriginalsNumber() throws java.io.IOException {
        Map<String, Integer> original = new java.util.HashMap<>();
        try (var in = SlotNames1201Test.class.getResourceAsStream("/slot-names-1.20.1.tsv")) {
            new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().forEach(l -> original.put(l.split("\t")[0], Integer.valueOf(l.split("\t")[1])));
        }
        assertEquals(150, original.size());
        assertEquals(original, SlotNames1201.names());
    }

    /** Each old number means the same slot to 1.21.1, so the map is of use there; the armour of a horse is the one that moved. */
    @Test
    void theGameStillKnowsTheNumbers() {
        SlotNames1201.names().forEach((name, number) -> {
            SlotRange now = SlotRanges.nameToIds(name);
            if (name.equals("horse.armor")) {
                assertNull(now);
                return;
            }
            assertNotNull(now, name);
            assertEquals(1, now.size(), name);
            assertEquals(number, now.slots().getInt(0), name);
        });
    }
}
