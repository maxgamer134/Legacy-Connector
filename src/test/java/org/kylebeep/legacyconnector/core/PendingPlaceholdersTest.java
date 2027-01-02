package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class PendingPlaceholdersTest {
    @Test
    void thePlaceholderGoesAndANoteWithDataStays() {
        var pending = new HashMap<BlockPos, CompoundTag>();
        var dummy = new CompoundTag();
        dummy.putString("id", "DUMMY");
        var chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        pending.put(new BlockPos(1, 2, 3), dummy);
        pending.put(new BlockPos(4, 5, 6), chest);

        PendingPlaceholders.removed(pending, new BlockPos(1, 2, 3));
        PendingPlaceholders.removed(pending, new BlockPos(4, 5, 6));
        PendingPlaceholders.removed(pending, new BlockPos(7, 8, 9));

        assertEquals(java.util.Set.of(new BlockPos(4, 5, 6)), pending.keySet());
    }
}
