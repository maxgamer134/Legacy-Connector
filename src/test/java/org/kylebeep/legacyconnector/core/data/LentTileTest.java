package org.kylebeep.legacyconnector.core.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class LentTileTest {
    private static CompoundTag hopper(int cooldown, int coal) {
        var tag = new CompoundTag();
        tag.putString("id", "Hopper");
        tag.putInt("x", 1);
        tag.putInt("TransferCooldown", cooldown);
        var items = new ListTag();
        if (coal > 0) {
            var stack = new CompoundTag();
            stack.putByte("Count", (byte) coal);
            items.add(stack);
        }
        tag.put("Items", items);
        return tag;
    }

    @Test
    void aClockThatWentOnTakesNothing() {
        assertTrue(LentTile.untouched(hopper(0, 5), hopper(-1, 5)));
        var moved = hopper(0, 5);
        moved.putInt("x", 9);
        assertTrue(LentTile.untouched(moved, hopper(-1, 5)));
    }

    @Test
    void whatWasTakenOrPutInCounts() {
        assertFalse(LentTile.untouched(hopper(-1, 4), hopper(-1, 5)));
        assertFalse(LentTile.untouched(hopper(-1, 6), hopper(-1, 5)));
        var named = hopper(-1, 5);
        named.putString("CustomName", "mine");
        assertFalse(LentTile.untouched(named, hopper(-1, 5)));
    }

    @Test
    void nothingIsKnownOfAnEmptyOne() {
        assertFalse(LentTile.untouched(new CompoundTag(), new CompoundTag()));
    }
}
