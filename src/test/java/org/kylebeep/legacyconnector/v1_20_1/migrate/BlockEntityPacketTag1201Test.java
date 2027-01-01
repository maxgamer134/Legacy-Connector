package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class BlockEntityPacketTag1201Test {
    @Test
    void anEmptyTagIsNoTagAsBefore121() {
        assertNull(ApiCompat.nullIfEmpty(new CompoundTag()));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("hasUpdated", false);
        assertSame(tag, ApiCompat.nullIfEmpty(tag));
    }
}
