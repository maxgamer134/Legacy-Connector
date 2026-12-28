package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

/** What a mod's object could not read is not lost with the next save. */
class UnreadDataTest {
    private int held;
    private boolean broken = true;

    private void read(Tag tag) {
        if (broken) {
            held = 1;
            throw new IllegalStateException("cannot read this");
        }
        held = ((IntTag) tag).getAsInt();
    }

    private Tag write() {
        return IntTag.valueOf(held);
    }

    @Test
    void theDataStaysUntilTheObjectHoldsSomethingNew() {
        var unread = new UnreadData();
        Tag saved = IntTag.valueOf(12);
        assertNotNull(unread.read("bag", saved, () -> read(saved), this::write));
        assertEquals(saved, unread.write("bag", this::write));
        assertEquals(saved, unread.write("bag", () -> {
            throw new IllegalStateException("cannot save either");
        }));
        held = 5;
        assertEquals(IntTag.valueOf(5), unread.write("bag", this::write));
        held = 1;
        assertEquals(IntTag.valueOf(1), unread.write("bag", this::write), "the old data is gone for good now");
    }

    @Test
    void readAgainItIsForgotten() {
        var unread = new UnreadData();
        Tag saved = IntTag.valueOf(12);
        unread.read("bag", saved, () -> read(saved), this::write);
        broken = false;
        assertNull(unread.read("bag", IntTag.valueOf(1), () -> read(IntTag.valueOf(1)), this::write));
        assertEquals(IntTag.valueOf(1), unread.write("bag", this::write));
    }

    private Tag cannot() {
        throw new IllegalStateException("cannot save yet");
    }

    /** What it writes the first time it can is no news: it may be the little it has held since it failed. */
    @Test
    void oneThatCannotSaveAtFirstKeepsItsDataToo() {
        var unread = new UnreadData();
        Tag saved = IntTag.valueOf(12);
        unread.read("bag", saved, () -> read(saved), this::cannot);
        assertEquals(saved, unread.write("bag", this::cannot));
        assertEquals(saved, unread.write("bag", this::write));
        assertEquals(saved, unread.write("bag", this::write));
        held = 5;
        assertEquals(IntTag.valueOf(5), unread.write("bag", this::write));
    }

    @Test
    void inASharedTagToo() throws Exception {
        var unread = new UnreadData();
        CompoundTag tag = TagParser.parseCompoundFully("{Mana:12,Health:20f}");
        assertNotNull(unread.readShared("mana", tag, t -> read(t.get("Mana")), t -> cannot()));
        CompoundTag out = TagParser.parseCompoundFully("{Health:3f}");
        unread.writeShared("mana", out, t -> t.put("Mana", write()));
        assertEquals(TagParser.parseCompoundFully("{Mana:12,Health:3f}"), out);
        held = 7;
        unread.writeShared("mana", out, t -> t.put("Mana", write()));
        assertEquals(7, out.getIntOr("Mana", 0));
    }

    /** Saved and loaded again and again while it can do neither; other objects' keys that are gone since stay gone. */
    @Test
    void inASharedTagOneThatNeverSavesKeepsItsDataOverRestarts() throws Exception {
        CompoundTag tag = TagParser.parseCompoundFully("{Mana:12,Name:'old',Health:20f}");
        for (int start = 0; start < 3; start++) {
            var unread = new UnreadData();
            assertNotNull(unread.readShared("mana", tag, t -> read(t.get("Mana")), t -> cannot()));
            tag = TagParser.parseCompoundFully("{Health:3f}");
            unread.writeShared("mana", tag, t -> cannot());
            assertNull(tag.get("Mana"));
            assertNull(tag.get("Name"));
            assertEquals(3, tag.getFloatOr("Health", 0.0F));
        }
        broken = false; // the mod was mended
        var unread = new UnreadData();
        assertNull(unread.readShared("mana", tag, t -> read(t.get("Mana")), t -> t.put("Mana", write())));
        assertEquals(12, held);
        CompoundTag out = TagParser.parseCompoundFully("{Health:3f}");
        unread.writeShared("mana", out, t -> t.put("Mana", write()));
        assertEquals(TagParser.parseCompoundFully("{Mana:12,Health:3f}"), out);
    }

    @Test
    void loadedFromDataWithoutItTheOldOneIsForgotten() {
        var unread = new UnreadData();
        Tag saved = IntTag.valueOf(12);
        unread.read("bag", saved, () -> read(saved), this::write);
        unread.forget("bag");
        assertEquals(IntTag.valueOf(1), unread.write("bag", this::write));
    }

    /** The old extended properties: several objects, one tag. */
    @Test
    void inASharedTagOnlyItsOwnKeysArePutBack() throws Exception {
        var unread = new UnreadData();
        CompoundTag tag = TagParser.parseCompoundFully("{Mana:12,Health:20f}");
        assertNotNull(unread.readShared("mana", tag, t -> read(t.get("Mana")), t -> t.put("Mana", write())));
        CompoundTag out = TagParser.parseCompoundFully("{Health:3f}");
        unread.writeShared("mana", out, t -> t.put("Mana", write()));
        assertEquals(TagParser.parseCompoundFully("{Mana:12,Health:3f}"), out);
        held = 7;
        unread.writeShared("mana", out, t -> t.put("Mana", write()));
        assertEquals(7, out.getIntOr("Mana", 0));
    }

    @org.junit.jupiter.api.Test
    void aWriterThatThrowsSavesWhatItReadOrWroteLast() {
        var data = new UnreadData();
        var saved = new net.minecraft.nbt.CompoundTag();
        saved.putInt("day", 5);
        data.read("cap", saved, () -> {}, () -> saved);
        java.util.function.Supplier<net.minecraft.nbt.Tag> broken = () -> {
            throw new IllegalStateException("a mod's writer");
        };
        org.junit.jupiter.api.Assertions.assertEquals(saved, data.write("cap", broken));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> data.write("never written", broken));

        // an extended property in the tag it shares with others
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("other", 1);
        data.writeShared("mana", tag, t -> t.putInt("Mana", 40));
        var next = new net.minecraft.nbt.CompoundTag();
        data.writeShared("mana", next, t -> {
            t.putInt("HalfWritten", 1);
            throw new IllegalStateException("a mod's writer");
        });
        var expected = new net.minecraft.nbt.CompoundTag();
        expected.putInt("Mana", 40);
        org.junit.jupiter.api.Assertions.assertEquals(expected, next);
    }

    @Test
    void aPropertyNamingItsDataOtherwiseKeepsItWhenItsFirstSaveFails() {
        var data = new UnreadData();
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Mana", 40);
        tag.putInt("other", 1);
        org.junit.jupiter.api.Assertions.assertNull(data.readShared("magic", tag, t -> {}, t -> t.putInt("Mana", 40)));
        var next = new net.minecraft.nbt.CompoundTag();
        data.writeShared("magic", next, t -> {
            throw new IllegalStateException("a mod's writer");
        });
        var expected = new net.minecraft.nbt.CompoundTag();
        expected.putInt("Mana", 40);
        org.junit.jupiter.api.Assertions.assertEquals(expected, next);
    }
}
