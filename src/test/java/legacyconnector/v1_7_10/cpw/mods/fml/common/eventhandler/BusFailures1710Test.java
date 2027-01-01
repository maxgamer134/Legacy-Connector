package legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A bus of a mod's own with a handler for the failures of its listeners. */
class BusFailures1710Test {
    public static class Ping extends Event {}

    public static class Failing {
        int calls;

        @SubscribeEvent(priority = EventPriority.HIGH)
        public void before(Ping event) {
            calls++;
        }

        @SubscribeEvent
        public void fail(Ping event) {
            throw new IllegalStateException("broken");
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public void after(Ping event) {
            calls++;
        }
    }

    public static class Changing {
        private final EventBus bus;

        Changing(EventBus bus) {
            this.bus = bus;
        }

        @SubscribeEvent
        public void fail(Ping event) {
            bus.register(new Failing());
            throw new IllegalStateException("broken");
        }
    }

    public static class Telling extends EventBus {
        final List<String> told = new ArrayList<>();

        @Override
        public void handleException(EventBus bus, Event event, IEventListener[] listeners, int index, Throwable throwable) {
            told.add(listeners.length + " " + index + " " + throwable.getMessage());
        }
    }

    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theHandlerIsToldAndTheFailureGoesToThePoster() {
        List<String> told = new ArrayList<>();
        EventBus bus = new EventBus((b, event, listeners, index, failure) -> {
            told.add(event.getClass().getSimpleName() + " " + listeners.length + " " + index + " " + failure.getMessage());
            assertInstanceOf(ASMEventHandler.class, listeners[index]);
        });
        Failing mod = new Failing();
        bus.register(mod);
        assertEquals("broken", assertThrows(IllegalStateException.class, () -> bus.post(new Ping())).getMessage());
        // ListenerListInst.buildCache puts each priority before its listeners: HIGH, before, NORMAL, fail, LOW, after
        assertEquals(List.of("Ping 6 3 broken"), told);
        assertEquals(1, mod.calls);
    }

    /** EventBus.post hands the array it walks to the handler: what a listener changed on the bus meanwhile is not in it. */
    @Test
    void theListenersAreThoseOfThePost() {
        List<String> told = new ArrayList<>();
        EventBus bus = new EventBus((b, event, listeners, index, failure) -> {
            assertInstanceOf(ASMEventHandler.class, listeners[index]);
            told.add(listeners.length + " " + index);
        });
        bus.register(new Changing(bus));
        assertThrows(IllegalStateException.class, () -> bus.post(new Ping()));
        assertEquals(List.of("2 1"), told);
    }

    @Test
    void aBusClassOfTheModsOwnHandlesItsFailures() {
        Telling bus = new Telling();
        bus.register(new Failing());
        assertThrows(IllegalStateException.class, () -> bus.post(new Ping()));
        assertEquals(List.of("6 3 broken"), bus.told);
    }

    @Test
    void aBusWithoutAHandlerGoesOn() {
        EventBus bus = new EventBus();
        Failing mod = new Failing();
        bus.register(mod);
        assertFalse(bus.post(new Ping()));
        assertEquals(2, mod.calls);
        assertThrows(IllegalArgumentException.class, () -> new EventBus((IEventExceptionHandler) null));
    }
}
