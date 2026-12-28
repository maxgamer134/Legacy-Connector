package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** A mod writes into the tag it was given long after it asked for it. */
class DimensionData1152Test {
    @Test
    void theTagsAreLiveAndSavedWhenTheyChange() {
        DimensionData1152 data = new DimensionData1152(new CompoundTag());
        CompoundTag tag = data.get("minecraft:overworld");
        data.save(new CompoundTag(), null);
        assertFalse(data.isDirty());
        tag.putLong("time", 5);
        assertTrue(data.isDirty());
        assertSame(tag, data.get("minecraft:overworld"));
        CompoundTag written = data.save(new CompoundTag(), null);
        assertFalse(data.isDirty());
        tag.putLong("time", 6);
        assertEquals(5, new DimensionData1152(written).get("minecraft:overworld").getLongOr("time", 0L));
    }
}
