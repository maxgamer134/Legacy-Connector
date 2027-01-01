package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** An entry a translated mod registers through a native library's registrar: its failure must not end the registry event of that registrar. */
class LibraryEntries1201Test {
    private static final NoClassDefFoundError GONE = new NoClassDefFoundError("lib/GoneItem");

    private static Object fails() {
        throw GONE;
    }

    @Test
    void aFailingEntryOfATranslatedModBecomesTheStandIn() {
        Object standIn = new Object();
        assertSame(standIn, LibraryEntries1201.supply(LibraryEntries1201Test::fails, true, t -> "oldmod", t -> {
            assertSame(GONE, t);
            return standIn;
        }));
    }

    @Test
    void aFailureWithoutATranslatedModStaysTheRegistrars() {
        assertSame(GONE, assertThrows(NoClassDefFoundError.class, () -> LibraryEntries1201.supply(LibraryEntries1201Test::fails, true, t -> null,
                t -> "stand-in")));
    }

    @Test
    void containmentOffChangesNothing() {
        Function<Throwable, String> owner = t -> "oldmod";
        assertThrows(NoClassDefFoundError.class, () -> LibraryEntries1201.supply(LibraryEntries1201Test::fails, false, owner, t -> "stand-in"));
    }

    @Test
    void aRegistryWithoutAStandInStillFails() {
        assertThrows(NoClassDefFoundError.class, () -> LibraryEntries1201.supply(LibraryEntries1201Test::fails, true, t -> "oldmod", t -> {
            throw GONE;
        }));
    }

    @Test
    void anEntryThatWorksIsRegisteredAsItIs() {
        assertEquals("entry", LibraryEntries1201.supply(() -> "entry", true, t -> "oldmod", t -> "stand-in"));
    }
}
