package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/**
 * 1.21.1's merchant offers packet holds a copy of the list, where 1.20.1's held the list itself: what a 1.20.1 mod keeps on a list or an offer (MoreJS's
 * disabled flag) reaches the copy through the old tag work points ({@code createTag} then the NBT constructor's {@code lc$loaded}).
 */
class MerchantCopy1201Test {
    static final class Holder implements LegacyNbtHooks1201.Saved, LegacyNbtHooks1201.Loaded {
        boolean flag;
        CompoundTag loaded;

        @Override
        public CompoundTag createTag() {
            CompoundTag tag = new CompoundTag();
            if (flag) tag.putBoolean("mod$flag", true);
            return tag;
        }

        @Override
        public void lc$loaded(CompoundTag tag) {
            loaded = tag;
            flag = tag.getBooleanOr("mod$flag", false);
        }
    }

    @Test
    void whatLegacyCodeAddsToTheTagReachesTheCopy() {
        Holder original = new Holder();
        original.flag = true;
        Holder copy = new Holder();
        Merchant1201.copied(original, copy);
        assertTrue(copy.flag);
    }

    @Test
    void nothingAddedMeansNoLoadCall() {
        Holder copy = new Holder();
        Merchant1201.copied(new Holder(), copy);
        assertNull(copy.loaded);
        assertFalse(copy.flag);
    }

    @Test
    void objectsWithoutTheWorkPointsAreLeftAlone() {
        Merchant1201.copied("not an offer", new Holder());
        Merchant1201.copied(new Holder(), "not an offer");
    }

}
