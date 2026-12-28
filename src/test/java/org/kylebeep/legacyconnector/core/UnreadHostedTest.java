package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** A stand-in block entity saves its own contents and keeps the data it stands for beside them; a chunk's saved entities are told from others. */
class UnreadHostedTest {
    private static final List<CompoundTag> READ = new ArrayList<>();

    /** A reader that throws on tags with "broken". */
    private static final Function<CompoundTag, String> LOAD = t -> {
        assertFalse(t.contains(UnreadHosted.KEY) || t.contains(UnreadHosted.DISPLACED_KEY), "our keys reach the mod's reader");
        READ.add(t);
        return t.getBooleanOr("broken", false) ? null : t.getStringOr("name", "");
    };

    private static CompoundTag tag(String name, boolean broken) {
        var t = new CompoundTag();
        t.putString("name", name);
        if (broken) t.putBoolean("broken", true);
        return t;
    }

    private static UnreadHosted.Loaded<String> read(CompoundTag tag) {
        return UnreadHosted.read(tag, LOAD, () -> "fresh", own -> !own.getStringOr("name", "").equals("empty"));
    }

    @Test
    void theOriginalThatStillFailsStaysBesideTheStandInsOwnData() {
        var saved = UnreadHosted.write(tag("standin", false), tag("original", true), null);
        var loaded = read(saved);
        assertEquals("standin", loaded.value());
        assertEquals(tag("original", true), loaded.original());
        assertFalse(loaded.shelved());
        assertEquals(saved, UnreadHosted.write(tag("standin", false), loaded.original(), loaded.displaced()));
    }

    @Test
    void theOriginalThatLoadsAgainIsUsedAndTheStandInsContentsAreKept() {
        var loaded = read(UnreadHosted.write(tag("put in", false), tag("original", false), null));
        assertEquals("original", loaded.value());
        assertNull(loaded.original());
        assertTrue(loaded.shelved());
        assertEquals(tag("put in", false), loaded.displaced().getCompoundOrEmpty(0));
        // saved again, and loaded as an ordinary block entity: the shelved data is still there, with no second warning
        var next = read(UnreadHosted.write(tag("original", false), loaded.original(), loaded.displaced()));
        assertEquals("original", next.value());
        assertNull(next.original());
        assertFalse(next.shelved());
        assertEquals(loaded.displaced(), next.displaced());
    }

    @Test
    void anEmptyStandInLeavesNothingBehind() {
        var loaded = read(UnreadHosted.write(tag("empty", false), tag("original", false), null));
        assertFalse(loaded.shelved());
        var saved = UnreadHosted.write(tag("original", false), loaded.original(), loaded.displaced());
        assertFalse(UnreadHosted.hasKept(saved));
    }

    @Test
    void whenBothFailBothAreKept() {
        var shelved = new ListTag();
        shelved.add(tag("earlier", false));
        var loaded = read(UnreadHosted.write(tag("standin", true), tag("original", true), shelved));
        assertEquals("fresh", loaded.value());
        assertEquals(tag("original", true), loaded.original());
        assertEquals(List.of(tag("earlier", false), tag("standin", true)), List.copyOf(loaded.displaced()));
    }

    @Test
    void dataThatFailsAfterItLoadedOnceIsKeptAsTheOriginal() {
        var shelved = new ListTag();
        shelved.add(tag("earlier", false));
        var loaded = read(UnreadHosted.write(tag("again", true), null, shelved));
        assertEquals("fresh", loaded.value());
        assertEquals(tag("again", true), loaded.original());
        assertEquals(shelved, loaded.displaced());
    }

    @Test
    void onlyTheSavedEntitiesOfAChunkAreMarked() {
        var rider = tag("rider", false);
        var passengers = new ListTag();
        passengers.add(rider);
        var vehicle = tag("vehicle", false);
        vehicle.put("Passengers", passengers);
        var tags = List.of(vehicle);
        var lazy = Stream.of("one").map(s -> {
            assertTrue(UnreadHosted.isSavedInChunk(vehicle));
            assertTrue(UnreadHosted.isSavedInChunk(rider));
            // the same content elsewhere (a spawner's entry) is not the chunk's
            assertFalse(UnreadHosted.isSavedInChunk(rider.copy()));
            return s;
        });
        assertEquals(List.of("one"), UnreadHosted.readingChunk(lazy, tags).toList());
        assertFalse(UnreadHosted.isSavedInChunk(vehicle));
    }
}
