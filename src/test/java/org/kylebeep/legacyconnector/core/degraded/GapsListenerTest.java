package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** A listener of a shim bus is a suspect only when it was registered on a bus its event was posted on. */
class GapsListenerTest {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @interface Subscribe {}

    public static class Ping {
        public boolean canceled;
    }

    public static class Registered {
        @Subscribe
        public void onPing(Ping p) {}
    }

    public static class NeverRegistered {
        @Subscribe
        public void onPing(Ping p) {}
    }

    private static final ReflectiveEventBus.Adapter ADAPTER = new ReflectiveEventBus.Adapter() {
        @Override
        public Class<? extends Annotation> subscribeAnnotation() {
            return Subscribe.class;
        }

        @Override
        public Class<?> eventBaseClass() {
            return Ping.class;
        }

        @Override
        public int priority(Annotation subscribe) {
            return 0;
        }

        @Override
        public boolean receiveCanceled(Annotation subscribe) {
            return false;
        }

        @Override
        public boolean isCanceled(Object event) {
            return ((Ping) event).canceled;
        }
    };

    private static final String EVENT = Ping.class.getName().replace('.', '/');

    private static Gaps.Hook hook(Class<?> owner) {
        return new Gaps.Hook(owner.getName().replace('.', '/'), "onPing", "(L" + EVENT + ";)V", "listener", EVENT, "testmod");
    }

    @AfterEach
    void reset() {
        Gaps.reset();
    }

    @Test
    void onlyARegisteredListenerIsSuspected() {
        Gaps.add(hook(Registered.class));
        Gaps.add(hook(NeverRegistered.class));
        Gaps.watchEvents();
        ReflectiveEventBus bus = new ReflectiveEventBus("test", ADAPTER);
        bus.register(new Registered());
        // cancelled before it: registered and offered, and it does not run
        Ping ping = new Ping();
        ping.canceled = true;
        Gaps.postedObject(ping);
        bus.post(ping);
        List<String> suspects = Gaps.compare(key -> false).findings().stream().map(f -> f.hook().owner()).toList();
        assertEquals(List.of(Registered.class.getName().replace('.', '/')), suspects);
    }

    @Test
    void anotherBusDoesNotCount() {
        Gaps.add(hook(Registered.class));
        Gaps.watchEvents();
        ReflectiveEventBus listening = new ReflectiveEventBus("listening", ADAPTER);
        listening.register(new Registered());
        ReflectiveEventBus other = new ReflectiveEventBus("other", ADAPTER);
        Ping ping = new Ping();
        Gaps.postedObject(ping);
        other.post(ping);
        assertEquals(List.of(), Gaps.compare(key -> false).findings());
    }
}
