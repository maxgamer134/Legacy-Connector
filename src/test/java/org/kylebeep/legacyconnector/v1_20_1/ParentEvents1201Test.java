package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** A Forge listener of a parent event gets each of its children once: the layer's, NeoForge's and other mods'. */
class ParentEvents1201Test {
    public abstract static class ModParent extends LivingEvent {
        protected ModParent() {
            super(null);
        }
    }

    public static class ModEvent extends ModParent {}

    public static class ModEventChild extends ModEvent {}

    /** An event without its constructor: the listeners only count it. */
    private static <T extends Event> T blank(Class<T> type) throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
    }

    private static <T extends Event> List<Event> heard(Class<T> parent, Event... posted) {
        IEventBus bus = BusBuilder.builder().build();
        List<Event> got = new ArrayList<>();
        ForgeApi1201.addListenerSafe(bus, EventPriority.NORMAL, false, parent, (Consumer<T>) got::add);
        for (Event e : posted) bus.post(e);
        return got;
    }

    @Test
    void theLayersForgeEventsReachAListenerOfTheirParent() throws Exception {
        Event hurt = blank(LivingHurtEvent.class);
        Event tick = blank(Class.forName("legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingEvent$LivingTickEvent").asSubclass(Event.class));
        Event pickup = blank(Class.forName("legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.EntityItemPickupEvent").asSubclass(Event.class));
        assertEquals(List.of(hurt, tick, pickup), heard(LivingEvent.class, hurt, tick, pickup));
        assertEquals(List.of(hurt, tick, pickup), heard(EntityEvent.class, hurt, tick, pickup));
        assertEquals(List.of(pickup), heard(PlayerEvent.class, hurt, tick, pickup));
    }

    public abstract static class AbstractBelowConcrete extends ModEvent {}

    public static class Refused extends AbstractBelowConcrete {}

    @Test
    void aListenerForEveryEventHearsThem() throws Exception {
        Event hurt = blank(LivingHurtEvent.class);
        assertEquals(List.of(hurt), heard(Event.class, hurt));
        // the type read from the lambda, where the mod names none
        IEventBus bus = BusBuilder.builder().build();
        List<Event> got = new ArrayList<>();
        ForgeApi1201.addListenerSafe(bus, EventPriority.LOWEST, true, (Event e) -> got.add(e));
        bus.post(hurt);
        assertEquals(List.of(hurt), got);
    }

    /** The bus throws for such a class, which would take the listener's other events with it. */
    @Test
    void aClassTheBusRefusesIsLeftOut() {
        assertEquals(List.of(ModEvent.class), ParentEvents1201.registered(LivingEvent.class, List.of(ModEvent.class, Refused.class)));
        assertEquals(List.of(), ParentEvents1201.registered(LivingEvent.class, List.of(Refused.class)));
    }

    @Test
    void theNeoForgeEventBehindALayerEventIsNotDeliveredToo() throws Exception {
        assertEquals(List.of(), heard(LivingEvent.class, blank(LivingIncomingDamageEvent.class), blank(PlayerTickEvent.Pre.class)));
        assertEquals(List.of(), heard(PlayerEvent.class, blank(PlayerEvent.LoadFromFile.class)));
        // unless the listener names its parent itself
        assertEquals(1, heard(PlayerTickEvent.class, blank(PlayerTickEvent.Pre.class)).size());
    }

    @Test
    void aChildOfAConcreteChildComesOnce() throws Exception {
        Event multi = blank(BlockEvent.EntityMultiPlaceEvent.class);
        assertEquals(List.of(multi), heard(BlockEvent.class, multi));
    }

    @Test
    void modsOwnEventsAreFoundInTheScan() {
        Map<Type, List<Type>> scan = new HashMap<>();
        for (Class<?> c : new Class<?>[] {EntityEvent.class, LivingEvent.class, ModParent.class, ModEvent.class, ModEventChild.class, String.class})
            scan.computeIfAbsent(Type.getType(c.getSuperclass()), k -> new ArrayList<>()).add(Type.getType(c));
        Map<String, List<String>> events = ParentEvents1201.events(scan);
        assertEquals(List.of(Type.getInternalName(ModEvent.class)), events.get(Type.getInternalName(ModParent.class)));
        assertFalse(events.containsKey("java/lang/Object"));
        assertEquals(List.of(ModEvent.class), ParentEvents1201.registered(LivingEvent.class, List.of(ModParent.class, ModEvent.class, ModEventChild.class)));
    }

    @Test
    void noRegisteredEventIsBelowAnother() {
        for (Class<? extends Event> parent : List.of(LivingEvent.class, EntityEvent.class, PlayerEvent.class, BlockEvent.class, LevelEvent.class)) {
            var types = ForgeApi1201.concreteEvents(parent);
            assertTrue(types.size() > 3, parent.getName());
            for (Class<?> a : types) {
                assertFalse(Modifier.isAbstract(a.getModifiers()));
                for (Class<?> b : types) assertTrue(a == b || !a.isAssignableFrom(b), a + " and " + b);
            }
        }
    }

    @Test
    void theLeftOutEventsExist() throws Exception {
        for (String name : ParentEvents1201.NOT_IN_FORGE) assertTrue(Event.class.isAssignableFrom(Class.forName(name, false, getClass().getClassLoader())), name);
    }
}
