package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A bus made with its own exception handler tells it which listener failed, then throws to the poster. */
public class EventExceptionHandler1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    public static class Boom extends Event {
    }

    public static final class Failing {
        final IllegalStateException failure = new IllegalStateException("answers failure");

        @SubscribeEvent
        public void on(Boom event) {
            throw failure;
        }
    }

    @Test
    void theHandlerGetsTheBusEventListenerAndFailure() {
        var seen = new Object[5];
        IEventExceptionHandler handler = (bus, event, listeners, index, throwable) -> {
            seen[0] = bus;
            seen[1] = event;
            seen[2] = listeners;
            seen[3] = index;
            seen[4] = throwable;
        };
        var bus = new EventBus(handler);
        var failing = new Failing();
        bus.register(failing);
        var boom = new Boom();

        assertSame(failing.failure, assertThrows(IllegalStateException.class, () -> bus.post(boom)));

        assertSame(bus, seen[0]);
        assertSame(boom, seen[1]);
        assertSame(failing.failure, seen[4]);
        var reached = (IEventListener[]) seen[2];
        var failed = reached[(Integer) seen[3]];
        assertSame(failing.failure, assertThrows(IllegalStateException.class, () -> failed.invoke(boom)));
    }
}
