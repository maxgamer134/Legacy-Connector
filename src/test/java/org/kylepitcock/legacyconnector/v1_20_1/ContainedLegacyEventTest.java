package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import org.junit.jupiter.api.Test;

/** ATM7 run 88: a legacy BiomeLoadingEvent listener that throws must not stop the other listeners or the server. */
class ContainedLegacyEventTest {
    static final class Contained extends Event implements ContainedLegacyEvent {
    }

    static final class Plain extends Event {
    }

    @Test
    void aThrowingListenerOfAContainedEventIsContained() {
        Consumer<Contained> l = LoadGuard1201.legacyListener("lccontainedtest", e -> {
            throw new NoClassDefFoundError("Could not initialize class x.GeneratorRegistry");
        }, false);
        assertDoesNotThrow(() -> l.accept(new Contained()));
        assertDoesNotThrow(() -> l.accept(new Contained()), "a second failure is contained too (logged once)");
    }

    @Test
    void aThrowingListenerOfAnyOtherGameBusEventStillThrows() {
        Consumer<Plain> l = LoadGuard1201.legacyListener("lccontainedtest", e -> {
            throw new IllegalStateException("boom");
        }, false);
        assertThrows(IllegalStateException.class, () -> l.accept(new Plain()));
    }
}
