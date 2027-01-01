package legacyconnector.v1_7_10.net.minecraft.potion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.kylebeep.legacyconnector.GameForTests;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Two mods with one potion id: the one that moves takes no id a third mod's config is likely to name. */
class FreePotionIds1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aMovedPotionTakesAnIdFromTheTop() {
        Potion[] table = new Potion[256];
        assertEquals(255, Potion.mcc$firstFreeId(table));
        table[255] = Potion.moveSpeed;
        assertEquals(254, Potion.mcc$firstFreeId(table));
    }

    @Test
    void aTableOfLowIdsGrows() {
        // a mod that looks for the first free slot finds the one it found in the original
        assertEquals(128, Potion.mcc$firstFreeId(new Potion[128]));
        assertEquals(128, Potion.mcc$firstFreeId(new Potion[32]));
    }
}
