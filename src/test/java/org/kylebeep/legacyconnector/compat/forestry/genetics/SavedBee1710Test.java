package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A bee's age, generation and descent under the keys Forestry 4 saved them with. */
class SavedBee1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void forestrysOwnKeys() {
        NBTTagCompound old = new NBTTagCompound();
        old.setBoolean("IsAnalyzed", true);
        old.setInteger("Health", 12);
        old.setInteger("MaxH", 40);
        old.setBoolean("NA", false);
        old.setInteger("GEN", 7);
        Bee bee = new Bee(old);
        assertEquals(7, bee.getGeneration());
        assertFalse(bee.isNatural());
        assertEquals(12, bee.getHealth());
        NBTTagCompound saved = new NBTTagCompound();
        bee.writeToNBT(saved);
        assertEquals(7, saved.getInteger("GEN"));
        assertTrue(saved.hasKey("NA") && !saved.getBoolean("NA"));
        assertTrue(new Bee(new NBTTagCompound()).isNatural(), "nothing said is a pristine one");
    }

    @Test
    void theKeysOfEarlierBuilds() {
        NBTTagCompound old = new NBTTagCompound();
        old.setBoolean("IsNatural", false);
        old.setInteger("Generation", 3);
        Bee bee = new Bee(old);
        assertEquals(3, bee.getGeneration());
        assertFalse(bee.isNatural());
    }
}
