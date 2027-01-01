package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.Stream;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.EventBusErrorMessage;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventBusInvokeDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventExceptionHandler;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventListener;
import legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.client.Options;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;
import org.kylebeep.legacyconnector.v1_16_5.client.BooleanOption1165;
import org.kylebeep.legacyconnector.v1_16_5.client.Option1165;
import org.kylebeep.legacyconnector.v1_18_2.client.ReloadableIdSearchTree1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.MissingMappings1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMegaTreeGrower;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySearchRegistry;

/** Calls of Forge 36 and Minecraft 1.16.5 that mods make and nothing answered, each made as the mod's class makes it. */
class OldForgeCalls1165Test {
    private static final String V = "1.16.5";
    private static final String BUILDER = "net/neoforged/bus/api/BusBuilder";
    private static final String BUS = "net/neoforged/bus/api/IEventBus";
    private static final String API = "Llegacyconnector/v1_20_1/net/minecraftforge/eventbus/api/";
    private static final String REGISTRIES = "legacyconnector/v1_20_1/net/minecraftforge/registries/";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Ping extends Event implements ICancellableEvent {}

    private static Object builder(Object builder, String name, String desc, Object... more) {
        return OneCall1201.forge(V, BUILDER, name, desc, Stream.concat(Stream.of(builder), Stream.of(more)).toArray());
    }

    private static boolean post(IEventBus bus, Event event, IEventBusInvokeDispatcher dispatcher) {
        return (boolean) OneCall1201.forge(V, BUS, "post", "(Lnet/neoforged/bus/api/Event;" + API + "IEventBusInvokeDispatcher;)Z", bus, event, dispatcher);
    }

    @Test
    void theBuilderTellsItsSettings() {
        BusBuilder b = BusBuilder.builder();
        assertEquals(true, builder(b, "getTrackPhases", "()Z"));
        assertSame(b, builder(b, "setTrackPhases", "(Z)L" + BUILDER + ";", false));
        assertEquals(false, builder(b, "getTrackPhases", "()Z"));
        assertEquals(false, builder(b, "isStartingShutdown", "()Z"));
        b.startShutdown();
        assertEquals(true, builder(b, "isStartingShutdown", "()Z"));
        assertNull(builder(b, "getExceptionHandler", "()" + API + "IEventExceptionHandler;"));
    }

    @Test
    void aModsHandlerHearsOfTheListenerThatThrew() {
        List<Object> heard = new ArrayList<>();
        IEventExceptionHandler handler = (bus, event, listeners, index, error) -> heard.addAll(List.of(bus, event, listeners.length, index, error));
        BusBuilder b = BusBuilder.builder();
        assertSame(b, builder(b, "setExceptionHandler", "(" + API + "IEventExceptionHandler;)L" + BUILDER + ";", handler));
        assertSame(handler, builder(b, "getExceptionHandler", "()" + API + "IEventExceptionHandler;"));
        IEventBus bus = b.build();
        bus.addListener(EventPriority.HIGH, Ping.class, e -> {});
        IllegalStateException thrown = new IllegalStateException("broken");
        bus.addListener(Ping.class, e -> {
            throw thrown;
        });
        Ping ping = new Ping();
        assertSame(thrown, assertThrows(IllegalStateException.class, () -> bus.post(ping)));
        assertEquals(List.of(bus, ping, 2, 1, thrown), heard);
        heard.clear();
        assertSame(thrown, assertThrows(IllegalStateException.class, () -> post(bus, ping, IEventListener::invoke)));
        assertEquals(List.of(bus, ping, 2, 1, thrown), heard);
    }

    @Test
    void thePosterCallsTheListeners() {
        IEventBus bus = BusBuilder.builder().build();
        List<String> order = new ArrayList<>();
        bus.addListener(Ping.class, e -> order.add("second"));
        bus.addListener(EventPriority.HIGH, Ping.class, e -> order.add("first"));
        IEventBusInvokeDispatcher each = (listener, event) -> {
            order.add("before");
            listener.invoke(event);
        };
        assertFalse(post(bus, new Ping(), each));
        assertEquals(List.of("before", "first", "before", "second"), order);
        bus.addListener(Ping.class, e -> e.setCanceled(true));
        assertTrue(post(bus, new Ping(), each));
    }

    @Test
    void aBusThatIsShutDownPostsNothing() {
        IEventBus bus = BusBuilder.builder().build();
        List<Event> heard = new ArrayList<>();
        bus.addListener(Ping.class, heard::add);
        OneCall1201.forge(V, BUS, "shutdown", "()V", bus);
        bus.post(new Ping());
        assertFalse(post(bus, new Ping(), IEventListener::invoke));
        assertTrue(heard.isEmpty());
        bus.start();
        bus.post(new Ping());
        assertEquals(1, heard.size());
    }

    /** A mod's own bus, which hands on to another. */
    static final class Own implements IEventBus {
        final List<String> asked = new ArrayList<>();

        public boolean post(Event event, IEventBusInvokeDispatcher dispatcher) {
            asked.add("post");
            return true;
        }

        public void shutdown() {
            asked.add("shutdown");
        }

        @Override public void register(Object target) {}
        @Override public <T extends Event> void addListener(Consumer<T> c) {}
        @Override public <T extends Event> void addListener(Class<T> t, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(EventPriority p, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(EventPriority p, Class<T> t, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(EventPriority p, boolean r, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(EventPriority p, boolean r, Class<T> t, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(boolean r, Consumer<T> c) {}
        @Override public <T extends Event> void addListener(boolean r, Class<T> t, Consumer<T> c) {}
        @Override public void unregister(Object target) {}
        @Override public <T extends Event> T post(T event) { return event; }
        @Override public <T extends Event> T post(EventPriority p, T event) { return event; }
        @Override public void start() {}
    }

    @Test
    void aModsOwnBusAnswersItself() {
        Own bus = new Own();
        assertTrue(post(bus, new Ping(), IEventListener::invoke));
        OneCall1201.forge(V, BUS, "shutdown", "()V", bus);
        assertEquals(List.of("post", "shutdown"), bus.asked);
    }

    /** The text of the original's {@code formatTo}. */
    @Test
    void theErrorMessageListsTheListeners() {
        IEventListener listener = new IEventListener() {
            @Override
            public void invoke(Event event) {}

            @Override
            public String toString() {
                return "a listener";
            }
        };
        var message = new EventBusErrorMessage(new Ping(), 1, new IEventListener[] {listener, listener}, new IllegalStateException("broken"));
        StringBuilder out = new StringBuilder();
        message.formatTo(out);
        assertTrue(out.toString().startsWith("Exception caught during firing event: broken\n\tIndex: 1\n\tListeners:\n\t\t0: a listener\n\t\t1: a listener\n"
                + "java.lang.IllegalStateException: broken"), out.toString());
        assertEquals("", message.getFormattedMessage());
        assertNull(message.getThrowable());
        assertArrayEquals(new Object[0], message.getParameters());
    }

    @Test
    void aRegistryTakesAFactoryOfDummies() throws Exception {
        Class<?> factory = Class.forName((REGISTRIES + "IForgeRegistry$DummyFactory").replace('/', '.'));
        Object made = java.lang.reflect.Proxy.newProxyInstance(factory.getClassLoader(), new Class<?>[] {factory}, (p, m, a) -> null);
        String desc = "(L" + REGISTRIES + "IForgeRegistry$DummyFactory;)L" + REGISTRIES + "RegistryBuilder;";
        var builder = new RegistryBuilder<>();
        assertSame(builder, OneCall1201.virtual(V, REGISTRIES + "RegistryBuilder", "set", desc, builder, made));
        assertSame(builder, OneCall1201.virtual(V, REGISTRIES + "RegistryBuilder", "dummy", desc, builder, made));
    }

    @Test
    void theMissingNamesOfTheModThatWasNamed() throws Exception {
        var ofA = new MissingMappings1182.Mapping<Object>(null, ResourceLocation.parse("a:thing"), 1);
        var ofB = new MissingMappings1182.Mapping<Object>(null, ResourceLocation.parse("b:thing"), 2);
        var event = new MissingMappings1182<Object>(Object.class, ResourceLocation.parse("test:things"), null, List.of(ofA, ofB));
        assertEquals(List.of(ofA, ofB), event.getMappings(), "no mod is named and none is active");
        var info = (net.neoforged.neoforgespi.language.IModInfo) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.neoforged.neoforgespi.language.IModInfo.class}, (p, m, a) -> m.getReturnType() == String.class ? "b" : null);
        ModContainer b = new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
        OneCall1201.virtual(V, "org/kylebeep/legacyconnector/v1_18_2/migrate/MissingMappings1182", "setModContainer", "(Lnet/neoforged/fml/ModContainer;)V",
                event, b);
        assertEquals(List.of(ofB), event.getMappings());
        assertEquals(List.of(ofA, ofB), event.getAllMappings());
    }

    @Test
    void theWorldOfAFluidSource() throws Exception {
        var level = SmallLevel.make();
        var event = Allocated.of(CreateFluidSourceEvent.class);
        Allocated.set(event, BlockEvent.class, "level", level);
        assertSame(level, OneCall1201.virtual(V, "net/neoforged/neoforge/event/level/block/CreateFluidSourceEvent", "getLevel",
                "()Lnet/minecraft/world/level/LevelReader;", event));
    }

    @Test
    void aClientAboutToLogInKnowsNothingOfTheServer() {
        Connection c = new Connection(PacketFlow.CLIENTBOUND);
        var channel = new EmbeddedChannel(c);
        var told = channel.attr(io.netty.util.AttributeKey.<Object>valueOf("legacyconnector:connection_data"));
        told.set(new Object());
        OneCall1201.ofStatic(V, "legacyconnector/v1_20_1/net/minecraftforge/network/NetworkHooks", "registerClientLoginChannel",
                "(Lnet/minecraft/network/Connection;)V", c);
        assertNull(told.get());
    }

    private static void register(LegacySearchRegistry registry, Object key, Object tree) {
        String owner = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacySearchRegistry";
        OneCall1201.virtual(V, owner, "register", "(L" + owner + "$Key;Lnet/minecraft/client/searchtree/SearchTree;)V", registry, key, tree);
    }

    @Test
    void aModsSearchTreeIsGivenOutAndRefreshed() {
        int[] refreshed = new int[1];
        var tree = new ReloadableIdSearchTree1182<String>(s -> Stream.of(ResourceLocation.parse(s))) {
            @Override
            public synchronized void refresh() {
                super.refresh();
                refreshed[0]++;
            }
        };
        var registry = new LegacySearchRegistry();
        var key = new LegacySearchRegistry.Key<String>();
        register(registry, key, tree);
        assertSame(tree, registry.getTree(key));
        registry.onResourceManagerReload(null);
        assertEquals(1, refreshed[0]);
        register(registry, LegacySearchRegistry.CREATIVE_TAGS, tree);
        assertSame(tree, registry.getTree(LegacySearchRegistry.CREATIVE_TAGS), "a tree for the game's own key takes the place of the game's");
    }

    public static class Trees extends LegacyMegaTreeGrower {
        final List<Integer> asked = new ArrayList<>();

        public boolean placeMega(ServerLevel level, ChunkGenerator generator, BlockPos pos, BlockState state, Random random, int dx, int dz) {
            asked.addAll(List.of(dx, dz));
            return true;
        }
    }

    public static class NoTrees extends LegacyMegaTreeGrower {}

    @Test
    void aModPlacesTheBigTreeItself() {
        String owner = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMegaTreeGrower";
        var level = SmallLevel.make();
        BlockState sapling = Blocks.JUNGLE_SAPLING.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(-1, 0, 0), new BlockPos(0, 0, 1))) level.blocks.put(p.immutable(), sapling);
        var trees = new Trees();
        assertTrue(trees.growTree(level, null, BlockPos.ZERO, sapling, net.minecraft.util.RandomSource.create(1)));
        assertEquals(List.of(-1, 0), trees.asked);
        assertEquals(true, OneCall1201.ofStatic(V, owner, "isTwoByTwoSapling", "(Lnet/minecraft/world/level/block/state/BlockState;"
                + "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;II)Z", sapling, level, BlockPos.ZERO, -1, 0));
        assertEquals(false, OneCall1201.virtual(V, owner, "placeMega", PLACE, new NoTrees(), level, null, BlockPos.ZERO, sapling, new Random(), 0, 0),
                "a grower without a big tree");
    }

    private static final String PLACE = "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/Random;II)Z";

    @Test
    void theOptionsOfTheVideoSettings() throws Exception {
        for (boolean on : new boolean[] {true, false}) {
            var options = Allocated.of(Options.class);
            for (String field : List.of("enableVsync", "bobView")) {
                var value = Allocated.of(OptionInstance.class);
                Allocated.set(value, OptionInstance.class, "value", on);
                Allocated.set(options, Options.class, field, value);
            }
            for (String name : List.of("ENABLE_VSYNC", "VIEW_BOBBING")) {
                assertEquals(on, ((BooleanOption1165) Option1165.class.getField(name).get(null)).get(options), name);
            }
        }
    }
}
