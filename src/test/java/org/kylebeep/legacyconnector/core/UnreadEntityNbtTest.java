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
        assertEquals(41, next.getCompound(UnreadEntityNbt.KEY).getInt("Owned"));
        assertFalse(next.getCompound(UnreadEntityNbt.KEY).contains("Passengers"));
        assertFalse(next.contains("Owned"), "nothing of the old data comes back among the entity's own keys");

        var second = new UnreadEntityNbt();
        int[] read = new int[2];
        second.read(next, t -> {
            read[0] = t.getInt("Owned");
            read[1] = t.getInt("Air");
        }, e -> fail(e));
        assertArrayEquals(new int[] {41, 300}, read);
        assertFalse(second.write(new CompoundTag()));
    }

    /** A mod that saves its entity's name itself (as bare text) read the game's form of it after the kept time: the animal's name then had quotes. */
    @Test
    void theNameBesideKeptDataIsBareTextForTheMod() {
        var saved = new CompoundTag();
        saved.putString("CustomName", "Old Remy");
        var half = new UnreadEntityNbt();
        half.read(saved, true, t -> {}, e -> fail(e));
        for (String[] name : new String[][] {{"\"Sir \\\"Remy\\\"\"", "Sir \"Remy\""}, {"{\"text\":\"Remy\",\"color\":\"red\"}", "Remy"}}) {
            var next = new CompoundTag();
            next.putString("CustomName", name[0]); // what the game itself saves
            assertTrue(half.write(next));
            var read = new String[1];
            new UnreadEntityNbt().read(next, t -> read[0] = t.getString("CustomName"), e -> fail(e));
            assertEquals(name[1], read[0]);
            assertEquals(name[0], next.getString("CustomName"), "the saved data itself is left alone");
        }
    }

    /** Its start failed, so its reader passes over some of the data without a word. */
    @Test
    void whatAnEntityWasLoadedFromIsKeptUntilItWorks() {
        var saved = new CompoundTag();
        saved.putInt("Owned", 41);
        var half = new UnreadEntityNbt();
        half.read(saved, true, t -> {}, e -> fail(e));
        var next = new CompoundTag();
        assertTrue(half.write(next));
        assertEquals(41, next.getCompound(UnreadEntityNbt.KEY).getInt("Owned"));
        half.works();
        assertFalse(half.write(new CompoundTag()), "then it is the mod's to write");
        var whole = new UnreadEntityNbt();
        whole.read(saved, false, t -> {}, e -> fail(e));
        assertFalse(whole.write(new CompoundTag()));
    }
}
