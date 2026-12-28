package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** A hosted entity whose mod cannot read its data keeps it, over restarts, until the mod can. */
class UnreadEntityNbtTest {
    @Test
    void theDataIsKeptUntilItIsRead() {
        var saved = new CompoundTag();
        saved.putInt("Owned", 41);
        saved.putString("Passengers", "riders");
        var first = new UnreadEntityNbt();
        first.read(saved, t -> {
            t.remove("Owned");
            throw new IllegalStateException("cannot read");
        }, e -> {});
        var next = new CompoundTag();
        next.putInt("Air", 300);
        assertTrue(first.write(next));
        assertEquals(41, next.getCompoundOrEmpty(UnreadEntityNbt.KEY).getIntOr("Owned", 0));
        assertFalse(next.getCompoundOrEmpty(UnreadEntityNbt.KEY).contains("Passengers"));
        assertFalse(next.contains("Owned"), "nothing of the old data comes back among the entity's own keys");

        var second = new UnreadEntityNbt();
        int[] read = new int[2];
        second.read(next, t -> {
            read[0] = t.getIntOr("Owned", 0);
            read[1] = t.getIntOr("Air", 0);
        }, e -> fail(e));
        assertArrayEquals(new int[] {41, 300}, read);
        assertFalse(second.write(new CompoundTag()));
    }
}
