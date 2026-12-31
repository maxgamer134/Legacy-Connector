package org.kylebeep.legacyconnector.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventPriority;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.Test;

/** In one priority the listeners of the event's own class run before those of its parents, whoever registered first (read from Forge's ListenerList). */
class ChildListenersFirst1122Test {
    public static class Parent extends Event {}

    public static class Child extends Parent {}

    public static final List<String> RAN = new ArrayList<>();

    public static class OfParent {
        @SubscribeEvent
        public void normal(Parent e) {
            RAN.add("parent");
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public void high(Parent e) {
            RAN.add("parent high");
        }
    }

    public static class OfChild {
        final String name;

        public OfChild(String name) {
            this.name = name;
        }

        @SubscribeEvent
        public void normal(Child e) {
            RAN.add(name);
        }
    }

    @Test
    void theChildsListenersComeFirst() {
        RAN.clear();
        EventBus bus = new EventBus();
        bus.register(new OfParent());
        bus.register(new OfChild("child"));
        bus.register(new OfChild("child 2"));
        bus.post(new Child());
        assertEquals(List.of("parent high", "child", "child 2", "parent"), RAN);
        RAN.clear();
        bus.post(new Parent());
        assertEquals(List.of("parent high", "parent"), RAN);
    }
}
