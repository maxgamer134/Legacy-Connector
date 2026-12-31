package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge's private map from a registered object to its handlers' entries, which mods read and edit by reflection. */
class ListenersMap1122Test {
    @Cancelable
    public static class Poked extends Event {}

    public static final class Receiver {
        final List<Event> got = new ArrayList<>();

        @SubscribeEvent public void poke(Poked event) {
            got.add(event);
        }
    }

    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static Object read(Object of, Class<?> owner, String name) throws Exception {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theMapHoldsTheHandlersAndEditingItChangesNoDispatch() throws Exception {
        EventBus bus = new EventBus();
        Receiver receiver = new Receiver();
        bus.register(receiver);
        Map<Object, ArrayList<IEventListener>> map = (Map<Object, ArrayList<IEventListener>>) (Object) read(bus, EventBus.class, "listeners");

        assertTrue(map.containsKey(receiver));
        assertEquals(1, map.get(receiver).size());
        ASMEventHandler handler = assertInstanceOf(ASMEventHandler.class, map.get(receiver).get(0));
        assertInstanceOf(ModContainer.class, read(handler, ASMEventHandler.class, "owner"));
        assertNotNull(read(handler, ASMEventHandler.class, "subInfo"));
        assertInstanceOf(IEventListener.class, read(handler, ASMEventHandler.class, "handler"));
        assertEquals("ASM: " + receiver + " poke(L" + Poked.class.getName().replace('.', '/') + ";)V",
                read(handler, ASMEventHandler.class, "readable"));

        map.remove(receiver);
        bus.register(new Receiver()); // brings the map up to date
        assertFalse(map.containsKey(receiver));
        Poked first = new Poked();
        bus.post(first);
        assertEquals(List.of(first), receiver.got);

        // Forge's unregister goes by the map: without an entry it returns at once
        bus.unregister(receiver);
        Poked second = new Poked();
        bus.post(second);
        assertEquals(List.of(first, second), receiver.got);

        Receiver other = new Receiver();
        bus.register(other);
        assertSame(map, read(bus, EventBus.class, "listeners"));
        assertEquals(1, map.get(other).size());
        bus.unregister(other);
        assertFalse(map.containsKey(other));
        bus.post(new Poked());
        assertEquals(List.of(), other.got);
    }

    public static class Prodded extends Event {}

    /** An object with two handlers. */
    public static final class Both {
        final List<String> got = new ArrayList<>();

        @SubscribeEvent public void poke(Poked event) {
            got.add("poke");
        }

        @SubscribeEvent public void prod(Prodded event) {
            got.add("prod");
        }
    }

    private static IEventListener named(List<IEventListener> handlers, String method) {
        return handlers.stream().filter(h -> h.toString().contains(" " + method + "(")).findFirst().orElseThrow();
    }

    /** Forge's lists held the very entries of the map: unregisterAll takes out the one it is given, and only that one. */
    @Test
    @SuppressWarnings("unchecked")
    void aHandlerOfTheMapIsTakenOffAlone() throws Exception {
        EventBus bus = new EventBus();
        int id = (int) read(bus, EventBus.class, "busID");
        Both both = new Both();
        bus.register(both);
        Map<Object, ArrayList<IEventListener>> map = (Map<Object, ArrayList<IEventListener>>) (Object) read(bus, EventBus.class, "listeners");
        IEventListener poke = named(map.get(both), "poke");
        ListenerList.unregisterAll(id, poke);
        bus.post(new Poked());
        assertEquals(List.of(), both.got);
        bus.post(new Prodded());
        assertEquals(List.of("prod"), both.got);
        assertEquals(2, map.get(both).size(), "the map keeps its entry");

        // the same entry put into a list again is heard again
        new Poked().getListenerList().register(id, EventPriority.LOWEST, poke);
        bus.post(new Poked());
        assertEquals(List.of("prod", "poke"), both.got);
        ListenerList.unregisterAll(id, poke);
        bus.post(new Poked());
        assertEquals(List.of("prod", "poke"), both.got);

        bus.unregister(both);
        bus.post(new Prodded());
        assertEquals(List.of("prod", "poke"), both.got);
    }

    @Test
    void aHandlerOfAnEventsListIsTakenOffThatList() throws Exception {
        EventBus bus = new EventBus();
        int id = (int) read(bus, EventBus.class, "busID");
        Both both = new Both();
        bus.register(both);
        IEventListener prod = named(List.of(new Prodded().getListenerList().getListeners(id)), "prod");
        new Poked().getListenerList().unregister(id, prod); // not in this one
        bus.post(new Prodded());
        assertEquals(List.of("prod"), both.got);
        new Prodded().getListenerList().unregister(id, prod);
        bus.post(new Prodded());
        bus.post(new Poked());
        assertEquals(List.of("prod", "poke"), both.got);
        assertFalse(bus.mcc$hasListeners(Prodded.class));
    }

    /** Every way of taking an object out of the map leaves unregister nothing to do, as in Forge. */
    @Test
    @SuppressWarnings("unchecked")
    void anObjectTakenOutInAnyWayGoesOnHearing() throws Exception {
        List<java.util.function.BiConsumer<Map<Object, ArrayList<IEventListener>>, Object>> ways = List.of(
                (map, o) -> map.remove(o, map.get(o)),
                (map, o) -> map.keySet().removeIf(k -> k == o),
                (map, o) -> map.entrySet().removeIf(e -> e.getKey() == o),
                (map, o) -> {
                    for (var it = map.values().iterator(); it.hasNext();) {
                        it.next();
                        it.remove();
                    }
                },
                (map, o) -> map.clear());
        List<Integer> heard = new ArrayList<>(); // of every way, so that one that fails hides no other
        for (var way : ways) {
            EventBus bus = new EventBus();
            Receiver receiver = new Receiver();
            bus.register(receiver);
            way.accept((Map<Object, ArrayList<IEventListener>>) (Object) read(bus, EventBus.class, "listeners"), receiver);
            bus.unregister(receiver);
            bus.post(new Poked());
            heard.add(receiver.got.size());
        }
        assertEquals(List.of(1, 1, 1, 1, 1), heard);
    }
}
