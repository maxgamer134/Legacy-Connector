package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import org.junit.jupiter.api.Test;

/**
 * A registry helper whose subclass overrides the annotated handler and calls super when its module is on (Apotheosis's ModularDeferredHelper over
 * Placebo's DeferredHelper): put on a real bus through the layer, one event runs the parent's body exactly once.
 */
class OverriddenHandlerBus1201Test {
    public static class Ping extends Event {}

    public static class Helper {
        int calls;

        @SubscribeEvent
        public void register(Ping event) {
            calls++;
        }
    }

    public static class ModularHelper extends Helper {
        @Override
        @SubscribeEvent
        public void register(Ping event) {
            super.register(event);
        }
    }

    @Test
    void theParentBodyRunsOncePerEvent() {
        IEventBus bus = BusBuilder.builder().build();
        ModularHelper helper = new ModularHelper();
        ForgeApi1201.busRegister(bus, helper);
        bus.post(new Ping());
        assertEquals(1, helper.calls);
    }

    /** The per-method path a translated mod's own bus takes (load guard around each handler). */
    @Test
    void thePerMethodPathRunsTheParentBodyOncePerEvent() throws Exception {
        IEventBus bus = BusBuilder.builder().build();
        ModularHelper helper = new ModularHelper();
        java.lang.reflect.Method each = ForgeApi1201.class.getDeclaredMethod("registerEachMethod", IEventBus.class, Object.class);
        each.setAccessible(true);
        each.invoke(null, bus, helper);
        bus.post(new Ping());
        assertEquals(1, helper.calls);
    }
}
