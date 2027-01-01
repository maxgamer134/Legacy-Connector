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

    /** The table of a pack with EndlessIDs: still the ids a byte holds first. */
    @org.junit.jupiter.api.Test
    void aWideTableGivesTheSmallIdsFirst() {
        Potion[] table = new Potion[65536];
        assertEquals(255, Potion.mcc$firstFreeId(table));
        java.util.Arrays.fill(table, 0, 256, Potion.poison);
        assertEquals(256, Potion.mcc$firstFreeId(table));
        table[256] = Potion.poison;
        assertEquals(257, Potion.mcc$firstFreeId(table));
    }

    /** An id above 255 was saved as its lowest byte: another potion, or none. */
    @org.junit.jupiter.api.Test
    void anIdThatAByteCannotHoldIsSavedWhole() {
        Potion[] before = Potion.potionTypes;
        try {
            Potion.potionTypes = java.util.Arrays.copyOf(before, Math.max(before.length, 301));
            Potion.potionTypes[300] = Potion.poison;
            var tag = new PotionEffect(300, 77, 2, true).writeCustomPotionEffectToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
            assertEquals(-1, tag.getByte("Id"), "as EndlessIDs writes it");
            var read = PotionEffect.readCustomPotionEffectFromNBT(tag);
            assertEquals(300, read.getPotionID());
            assertEquals(77, read.getDuration());
            assertEquals(2, read.getAmplifier());
        } finally {
            Potion.potionTypes = before;
        }
    }

    @org.junit.jupiter.api.Test
    void aSmallIdIsSavedAsTheGameDoes() {
        var tag = new PotionEffect(Potion.poison.getId(), 77, 2).writeCustomPotionEffectToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
        assertEquals(19, tag.getByte("Id"));
        org.junit.jupiter.api.Assertions.assertFalse(tag.hasKey("IdExtended"));
        org.junit.jupiter.api.Assertions.assertFalse(PotionEffect.mcc$wide(255));
    }
}
