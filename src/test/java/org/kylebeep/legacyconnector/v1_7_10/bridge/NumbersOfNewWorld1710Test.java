package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place;

/** The numbers Forge 1.7.10 gives a mod's things in a new world, which a map packed into the mod was saved with (read from FMLControlledNamespacedRegistry.add). */
class NumbersOfNewWorld1710Test {
    @Test
    void blocksFillTheGapsAndItemsBeginAt4096() {
        List<Entry> blocks = new ArrayList<>(), items = new ArrayList<>();
        for (int i = 0; i < 100; i++) blocks.add(new Entry("somemod:b" + i, false, 423 + i, 423 + i, Place.LOW));
        blocks.add(new Entry("minecraft:bee_nest", true, 900, 20900, Place.LOW));
        items.add(new Entry("somemod:b5", false, 428, 428, Place.PLAIN)); // the block's item
        items.add(new Entry("somemod:sword", false, 4096, 4096, Place.PLAIN));
        items.add(new Entry("minecraft:honeycomb", true, 7, 20007, Place.PLAIN));
        items.add(new Entry("somemod:ring", false, 4099, 4099, Place.PLAIN));
        var ids = OriginalBlocks1710.numbersOfNewWorld(blocks, items);
        assertEquals("somemod:b0", ids.blocks().get(165));
        assertEquals("somemod:b4", ids.blocks().get(169));
        assertNull(ids.blocks().get(170), "the game's own");
        assertEquals("somemod:b5", ids.blocks().get(176));
        assertEquals("somemod:b84", ids.blocks().get(255));
        assertEquals("somemod:b85", ids.blocks().get(423), "256 to 422 are the game's items");
        assertEquals(100, ids.blocks().size());
        assertEquals("somemod:b5", ids.items().get(176));
        assertEquals("somemod:sword", ids.items().get(4096));
        assertEquals("somemod:ring", ids.items().get(4097));
    }
}
